package fun.aloyenz.stfr.reactor.simulation;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Heatable;
import com.hbm.render.misc.EnumSymbol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

/** Isolated online physics with unlimited supplies and continuously emptied outputs. */
@EnabledIfSystemProperty(named = "stfr.coolingReport", matches = ".+")
public class StfrCoolingMatrixTest {

    private static final boolean LONG = Boolean.getBoolean("stfr.coolingLong");
    private static final int TICKS = LONG ? 36000 : 12000, WINDOW = 1200, FAILURE = 6000;
    private static final String[] FUELS = {"deuterium", "deuterium+tritium", "tritium", "deuterium+helium3", "helium3",
            "hydrogen+boron11", "deuterium+tritium+lithium6+deuterium", "balefire", "schrabidium"};

    static FluidType fluid(String name) {
        return new FluidType("MATRIX_" + name, 0, 0, 0, 0, EnumSymbol.NONE);
    }

    public static final class Bench implements StfrThermalResources, StfrCoolingLoop.Tanks {

        public final StfrCoolingLoop loop = new StfrCoolingLoop(this);
        int cold, hot, water;
        public void reset(StfrCoolingConfig.Profile p) {
            fill(StfrCoolingLoop.CAPACITY, 0);
        }

        public int cold() {
            return cold;
        }

        public int hot() {
            return hot;
        }

        public void fill(int a, int b) {
            cold = a;
            hot = b;
        }

        public int waterAmount() {
            return 1000000;
        }

        public int steamRoom() {
            return 1000000;
        }

        public int productRoom() {
            return 1000000;
        }

        public void consumeWater(int amount) {
            water += amount;
        }

        public int produceSteam(int amount) {
            return amount;
        }

        public int produceHelium(int amount) {
            return amount;
        }

        public double coolSecondary(double temperature, double fraction) {
            return loop.removeHeat(temperature, fraction);
        }
    }

    @Test
    void sweep() throws Exception {
        Path file = Path.of(System.getProperty("stfr.coolingReport"));
        Files.createDirectories(file.getParent());
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try (BufferedWriter out = Files.newBufferedWriter(file)) {
            Fluids.WATER = fluid("WATER");
            Fluids.STEAM = fluid("STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            var config = StfrCoolingConfig.defaults();
            for (var p : config.secondary) {
                p.bind(fluid(p.fluid).setTemp(switch (p.fluid) {
                    case "SODIUM" -> 400;
                    case "LEAD" -> 350;
                    case "PERFLUOROMETHYL" -> 15;
                    case "COOLANT" -> 20;
                    default -> throw new IllegalArgumentException(p.fluid);
                }), null);
            }
            out.write("fuel,feed,suppression,secondary,event,ticks,status,case_C,peak_C,drift_C_min,"
                    + "theta,pressure,case_pressure,shield,power,water_mB_tick,secondary_mB_tick,HE_tick\n");
            var jobs = new ArrayList<Callable<String>>();
            for (String fuel : FUELS) {
                for (int feed : new int[]{10, 28, 60, 100}) {
                    for (int suppression : new int[]{90, 50, 0}) {
                        if (LONG && (suppression != 50 || feed != 28 && feed != 60))
                            continue;
                        jobs.add(() -> {
                            StringBuilder rows = new StringBuilder();
                            run(rows, fuel, feed, suppression, null, "normal");
                            for (var p : config.secondary) {
                                run(rows, fuel, feed, suppression, p, "normal");
                                if (!LONG && suppression == 50 && feed >= 28) {
                                    run(rows, fuel, feed, suppression, p, "half_flow");
                                    run(rows, fuel, feed, suppression, p, "pump_off");
                                    run(rows, fuel, feed, suppression, p, "four_stabilizers");
                                }
                            }
                            return rows.toString();
                        });
                    }
                }
            }
            var pool = Executors.newFixedThreadPool(Math.min(6, Runtime.getRuntime().availableProcessors()));
            try {
                var results = jobs.stream().map(pool::submit).toList();
                for (var result : results) {
                    out.write(result.get());
                    out.flush();
                }
            } finally {
                pool.shutdownNow();
            }
        } finally {
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    private static void run(StringBuilder out, String fuel, int feed, int suppression, StfrCoolingConfig.Profile p,
            String event) {
        var bench = new Bench();
        if (p != null)
            bench.loop.bind(p);
        var core = new StfrCoreSimulation();
        core.beginStartup();
        String[] ids = fuel.split("[+]");
        var feeds = new StfrFuelFeed[4];
        for (int i = 0; i < feeds.length; i++) {
            feeds[i] = new StfrFuelFeed();
            core.inject(ids[i % ids.length], 37500);
        }
        core.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        core.caseTemperature = 300;
        core.rotation = 120000000;
        core.restabilize();
        double peak = 300, start = 0, min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        double power = 0, water = 0, secondary = 0, energy = 0;
        String status = "complete";
        int ticks = 0;
        for (int t = 0; t < TICKS; t++) {
            if (t == TICKS - WINDOW)
                start = core.caseTemperature;
            int stabilizers = 6;
            long budget = 1000000;
            if (t == FAILURE && event.equals("half_flow"))
                bench.loop.adjust(-50);
            if (t >= FAILURE && event.equals("pump_off"))
                budget = 0;
            if (t >= FAILURE && event.equals("four_stabilizers"))
                stabilizers = 4;
            bench.reset(p);
            bench.water = 0;
            long used = p == null ? 0 : bench.loop.advance(core.caseTemperature, true, false, budget);
            for (int i = 0; i < feeds.length; i++)
                feeds[i].tick(core, feed * .0024, ids[i % ids.length], () -> 1);
            core.tick(bench, stabilizers, feed, suppression, 60, feed, 0, 100, true, 1);
            ticks++;
            if (!Double.isFinite(core.caseTemperature + core.coreTemperature + core.pressure + core.reactionPower))
                throw new AssertionError(fuel + " at " + ticks);
            peak = Math.max(peak, core.caseTemperature);
            if (t >= TICKS - WINDOW) {
                min = Math.min(min, core.caseTemperature);
                max = Math.max(max, core.caseTemperature);
                power += core.reactionPower;
                water += bench.water;
                secondary += bench.hot;
                energy += used;
            }
            if (core.caseTemperature >= 1010)
                status = "overheat";
            else if (core.pressure >= 5000000)
                status = "pressure";
            else if (core.casePressure >= 80000)
                status = "case_pressure";
            else if (core.shield <= 0)
                status = "shield";
            else if (!core.exists())
                status = "lost";
            else
                continue;
            break;
        }
        double drift = core.caseTemperature - start;
        if (status.equals("complete")) {
            if (power / WINDOW < .01)
                status = "inactive";
            else if (Math.max(max, start) - Math.min(min, start) <= 1)
                status = "flat";
            else
                status = drift > 0 ? "rising" : "falling";
        }
        out.append(String.format(Locale.ROOT, "%s,%d,%d,%s,%s,%d,%s,%.3f,%.3f,", fuel, feed, suppression,
                p == null ? "NONE" : p.fluid, event, ticks, status, core.caseTemperature, peak));
        out.append(String.format(Locale.ROOT, "%s,%.6f,%.1f,%.1f,%.2f,", ticks == TICKS ? Double.toString(drift) : "",
                core.coreTemperature / StfrCoreSimulation.CORE_TEMP_NOMINAL, core.pressure, core.casePressure,
                core.shield));
        out.append(ticks == TICKS
                ? String.format(Locale.ROOT, "%.5f,%.3f,%.3f,%.1f%n", power / WINDOW, water / WINDOW,
                        secondary / WINDOW, energy / WINDOW)
                : ",,,\n");
    }
}
