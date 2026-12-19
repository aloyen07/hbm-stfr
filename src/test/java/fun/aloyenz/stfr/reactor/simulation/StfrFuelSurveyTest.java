package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.StfrCoolingMatrixTest.fluid;
import static fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.CORE_TEMP_NOMINAL;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Heatable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

@EnabledIfSystemProperty(named = "stfr.fuelSurvey", matches = ".+")
class StfrFuelSurveyTest {

    private record Fuel(String channel, String mixture, double theta) {

    }
    private static final List<Fuel> FUELS = List.of(new Fuel("dt_fusion", "deuterium+tritium", .6),
            new Fuel("d_he3", "deuterium+helium3", 1.6), new Fuel("tt_fusion", "tritium", 1),
            new Fuel("he3_he3", "helium3", 2.4), new Fuel("h_b11", "hydrogen+boron11", 2.8),
            new Fuel("li6_capture", "deuterium+tritium+deuterium+lithium6", .6),
            new Fuel("balefire_burn", "balefire", 1), new Fuel("schrab_burn", "schrabidium", 1));
    private record Controls(Fuel fuel, int feed, int permeability, int suppression, int offset) {

    }
    private record Result(Controls controls, String status, double score, String line) {

    }

    @Test
    void survey() throws Exception {
        Path dir = Files.createDirectories(Path.of(System.getProperty("stfr.fuelSurvey")));
        var water = Fluids.WATER;
        var steam = Fluids.STEAM;
        var pool = Executors.newFixedThreadPool(Math.min(6, Runtime.getRuntime().availableProcessors()));
        try (var out = Files.newBufferedWriter(dir.resolve("runs.csv"))) {
            Fluids.WATER = fluid("SURVEY_WATER");
            Fluids.STEAM = fluid("SURVEY_STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            compareDD(dir);
            var lead = StfrCoolingConfig.defaults().find("LEAD");
            lead.bind(fluid("SURVEY_LEAD").setTemp(350), null);
            out.write("channel,feed,permeability,suppression,offset,start_theta,secondary,"
                    + "horizon,ticks,status,case_C,peak_C,theta,shield,peak_pressure,"
                    + "peak_case_pressure,target_U_tick,total_U_tick,target_pct,"
                    + "dd_pct,span_C,span_theta_pct,span_target_pct,passability_pct\n");
            var jobs = new ArrayList<Callable<Result>>();
            for (var fuel : FUELS)
                for (int feed : new int[]{2, 6, 12, 24, 40})
                    for (int permeability : new int[]{feed / 2, feed, feed * 3 / 2})
                        for (int suppression : new int[]{0, 50})
                            for (int offset : new int[]{10, 60}) {
                                var c = new Controls(fuel, feed, permeability, suppression, offset);
                                jobs.add(() -> run(c, lead, 2400));
                            }
            var shortlist = new ArrayList<Result>();
            for (var future : pool.invokeAll(jobs)) {
                var r = future.get();
                out.write(r.line);
                if (r.score > 0)
                    shortlist.add(r);
            }
            out.flush();
            jobs.clear();
            for (var fuel : FUELS) {
                shortlist.stream().filter(r -> r.controls.fuel == fuel)
                        .sorted(Comparator.comparingDouble(Result::score).reversed()).limit(3).forEach(r -> {
                            jobs.add(() -> run(r.controls, lead, 36000));
                            jobs.add(() -> run(r.controls, null, 36000));
                        });
            }
            // Resolve the narrow He-3 operating region near extinction with longer runs.
            var helium = FUELS.stream().filter(f -> f.channel.equals("he3_he3")).findFirst().orElseThrow();
            for (int feed : new int[]{3, 5, 7, 9, 11})
                for (int offset : new int[]{0, 10, 30})
                    jobs.add(() -> run(new Controls(helium, feed, feed / 2, 0, offset), null, 36000));
            for (var future : pool.invokeAll(jobs))
                out.write(future.get().line);
        } finally {
            pool.shutdownNow();
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    // Compare one TERF-style integer burn to the default composite integrator at a common reactivity.
    private static void compareDD(Path dir) throws Exception {
        try (BufferedWriter out = Files.newBufferedWriter(dir.resolve("dd.csv"))) {
            out.write("amount,theta,suppression,legacy_mu,composite_mu,legacy_U,composite_U\n");
            for (int amount : new int[]{50000, 150000, 300000})
                for (double theta : new double[]{.5, 1, 1.5})
                    for (int suppression : new int[]{0, 50, 90, 100}) {
                        var old = new StfrCoreSimulation();
                        old.coreTemperature = theta * CORE_TEMP_NOMINAL;
                        old.inject(StfrCoreSimulation.Fuel.DEUTERIUM, amount);
                        StfrLegacyReactions.tick(old, 4, suppression);
                        var core = new StfrCoreSimulation();
                        core.beginStartup();
                        core.inject("deuterium", amount);
                        core.coreTemperature = old.coreTemperature;
                        core.restabilize();
                        StfrCompositeCore.react(core, 4, suppression, 1);
                        out.write(String.format(Locale.ROOT, "%d,%.1f,%d,%.6f,%.6f,%.6f,%.6f%n", amount, theta,
                                suppression, old.reactionRate, core.reactionRate, old.reactionPower,
                                core.reactionPower));
                    }
        }
    }

    private static Result run(Controls c, StfrCoolingConfig.Profile secondary, int horizon) {
        var bench = new StfrCoolingMatrixTest.Bench();
        if (secondary != null)
            bench.loop.bind(secondary);
        var core = new StfrCoreSimulation();
        core.beginStartup();
        var ids = c.fuel.mixture.split("[+]");
        var feeds = new StfrFuelFeed[4];
        for (int i = 0; i < 4; i++) {
            feeds[i] = new StfrFuelFeed();
            core.inject(ids[i % ids.length], 37500);
        }
        core.coreTemperature = CORE_TEMP_NOMINAL * c.fuel.theta;
        core.caseTemperature = 300;
        core.rotation = 120000000;
        core.restabilize();
        int window = horizon == 2400 ? 400 : 1200;
        double peak = 300, pressure = 0, casing = 0, target = 0, total = 0, dd = 0;
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE, tMin = Double.MAX_VALUE, tMax = 0;
        double pMin = Double.MAX_VALUE, pMax = 0;
        String status = "complete";
        int ticks = 0;
        while (ticks < horizon) {
            bench.reset(secondary);
            if (secondary != null)
                bench.loop.advance(core.caseTemperature, true, false, 1000000);
            for (int i = 0; i < 4; i++)
                feeds[i].tick(core, c.feed * .0024, ids[i % ids.length], () -> 1);
            core.tick(bench, 6, c.feed, c.suppression, c.offset, c.permeability, 0, 100, true, 1);
            ticks++;
            if (!Double.isFinite(core.caseTemperature + core.coreTemperature + core.reactionPower + core.pressure))
                throw new AssertionError(c);
            peak = Math.max(peak, core.caseTemperature);
            pressure = Math.max(pressure, core.pressure);
            casing = Math.max(casing, core.casePressure);
            if (peak >= 1010)
                status = "overheat";
            else if (pressure >= 5000000 || casing >= 80000)
                status = "pressure";
            else if (core.shield <= 0 || !core.exists())
                status = "lost";
            if (!status.equals("complete"))
                break;
            if (ticks <= horizon - window)
                continue;
            var rates = core.composite().reactionEnergy;
            double p = rates.getOrDefault(c.fuel.channel, 0D);
            target += p;
            total += core.reactionPower;
            dd += rates.getOrDefault("legacy_dd", 0D);
            lo = Math.min(lo, core.caseTemperature);
            hi = Math.max(hi, core.caseTemperature);
            tMin = Math.min(tMin, core.coreTemperature);
            tMax = Math.max(tMax, core.coreTemperature);
            pMin = Math.min(pMin, p);
            pMax = Math.max(pMax, p);
        }
        double score = 0;
        String metrics = ",,,,,,";
        if (status.equals("complete")) {
            double fraction = total > 0 ? target / total : 0;
            double variation = target > 0 ? (pMax - pMin) * window / target : 0;
            double drift = tMax > 0 ? (tMax - tMin) / tMax : 0;
            if (target / window < .01)
                status = "inactive";
            else if (peak >= 950 || core.shield < 95)
                status = "warning";
            else if (hi - lo > 1 || drift > .01 || variation > .01)
                status = "drifting";
            else
                status = "flat";
            if (!status.equals("inactive") && !status.equals("warning"))
                score = target * fraction / (1 + variation + drift + (hi - lo) / 100);
            metrics = String.format(Locale.ROOT, "%.6f,%.6f,%.4f,%.4f,%.4f,%.5f,%.5f", target / window, total / window,
                    100 * fraction, total > 0 ? 100 * dd / total : 0, hi - lo, drift * 100, variation * 100);
        }
        String line = String.format(Locale.ROOT,
                "%s,%d,%d,%d,%d,%.1f,%s,%d,%d,%s,%.3f,%.3f,%.5f,%.2f,%.1f,%.1f,%s,%s%n", c.fuel.channel, c.feed,
                c.permeability, c.suppression, c.offset, c.fuel.theta, secondary == null ? "NONE" : secondary.fluid,
                horizon, ticks, status, core.caseTemperature, peak, core.coreTemperature / CORE_TEMP_NOMINAL,
                core.shield, pressure, casing, metrics, secondary == null ? "" : bench.loop.passability());
        return new Result(c, status, score, line);
    }
}
