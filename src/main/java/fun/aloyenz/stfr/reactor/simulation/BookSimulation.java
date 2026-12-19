package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.ONLINE;

import java.util.*;
import java.util.function.BiConsumer;

import net.minecraft.util.SoundEvent;

import fun.aloyenz.stfr.reactor.StfrIgnitionController;
import fun.aloyenz.stfr.reactor.StfrOperatingWarnings;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.control.StfrIgnition;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.experiment.CoreMath;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrEmergencyRules;
import fun.aloyenz.stfr.reactor.telemetry.OperatingLimits;
import fun.aloyenz.stfr.reactor.telemetry.ThermalCurve;
import fun.aloyenz.stfr.sound.STFRSounds;
import fun.aloyenz.stfr.sound.StfrSceneSounds;

/** World-free operator station. No tile entities, network commands or world clock. */
public final class BookSimulation {

    public enum Phase {

        OFFLINE,
        LOCKING,
        BREAKERS,
        STARTUP,
        RUNNING,
        STOPPING,
        ACCIDENT
    }
    public Phase phase = Phase.OFFLINE;
    public long ticks, generated;
    public int age, breakers, warnings, rotorVelocity;
    public long rotorAngle;
    // The world restores the stationary blocks when the moving models disappear.
    public float rotorDegrees() {
        return rotorVelocity == 0 ? 0 : (float) Math.toDegrees(rotorAngle * .001);
    }

    public BalanceExperiment balance(boolean example) {
        return new BalanceExperiment(this, core, tanks, example);
    }

    public PhysicsExperiment physicsSnapshot() {
        return new PhysicsExperiment(core, controls[ControlLayout.SUPPRESSION], controls[ControlLayout.OFFSET],
                working(), supply[8] / 100D, directGeneration, ticks);
    }

    public CoreMath mathSnapshot() {
        return new CoreMath(core.composite(), core.coreTemperature, core.pressureBonus, ticks);
    }

    public double shield() {
        return core.shield;
    }

    public float glow() {
        return (float) ignition.opacity();
    }
    public boolean directGeneration = true;
    public boolean key;
    public String[] fuels = {"", "", "deuterium", "deuterium", "deuterium", "deuterium"};
    public int[] amounts = {0, 0, 100000, 100000, 100000, 100000};
    public boolean[] broken = new boolean[6];
    public int[] controls = {28, 28, 28, 28, 28, 28, 50, 60, 28, 0, 100, 100, 1};
    public boolean[] infinite = {true, true, true, false};
    public long[] supply = {2000000000L, 2000000, 10000, 1000000, 10000, 10000, 10000, 1000000000, 100};
    public String coolant = "LEAD";
    public Map<Integer, String> alerts = new TreeMap<>();
    StfrCoreSimulation core() {
        return core;
    }

    double netHeat() {
        return tanks.loop.balance();
    }
    private StfrCoreSimulation core = new StfrCoreSimulation();
    private StfrIgnition ignition = new StfrIgnition();
    private StfrFuelFeed[] feeds = new StfrFuelFeed[6];
    private int shortage, range;
    private double peak;
    private transient SimulationTanks tanks;
    SimulationTanks simulationTanks() {
        return tanks;
    }

    StfrFuelFeed[] simulationFeeds() {
        return feeds;
    }

    // Checkpoint only mutable quantities. Tank bindings and catalog references are rebuilt locally.
    private int[] volumes;
    private long energy;
    private double[] flow;
    private Map<String, double[]> products;
    private int waterRatio, steamRatio;

    BookSimulation() {
        for (int i = 0; i < 6; i++)
            feeds[i] = new StfrFuelFeed();
    }

    BookSimulation(SteamRecipe recipe) {
        this();
        waterRatio = recipe.water();
        steamRatio = recipe.steam();
        tanks = new SimulationTanks(recipe);
        changeCoolant(coolant);
        tanks.water = 3600000;
    }

    public void changeCoolant(String id) {
        coolant = id;
        tanks.loop.bind(StfrCoolingConfig.current().find(id));
        tanks.fill(tanks.loop.profile == null ? 0 : StfrCoolingPhysics.CAPACITY, 0);
    }

    void capture() {
        volumes = new int[]{tanks.water, tanks.steam, tanks.cold, tanks.hot};
        energy = tanks.energy;
        var loop = tanks.loop;
        flow = new double[]{loop.circulation, loop.open, loop.leakRemainder, loop.input, loop.output};
        products = new LinkedHashMap<>();
        tanks.products.components.forEach((id, c) -> products.put(id, new double[]{c.volume.getFill(), c.pending}));
    }

    void restore() {
        tanks = new SimulationTanks(new SteamRecipe(waterRatio, steamRatio));
        changeCoolant(coolant);
        tanks.water = volumes[0];
        tanks.steam = volumes[1];
        tanks.fill(volumes[2], volumes[3]);
        tanks.energy = energy;
        var loop = tanks.loop;
        loop.circulation = flow[0];
        loop.open = flow[1];
        loop.leakRemainder = flow[2];
        loop.input = flow[3];
        loop.output = flow[4];
        products.forEach((id, v) -> {
            var c = tanks.products.components.get(id);
            if (c != null) {
                c.volume.setFill((int) v[0]);
                c.pending = v[1];
            }
        });
    }

    public void load(int side, String id, int mb) {
        fuels[side] = id;
        amounts[side] = mb;
        feeds[side].clear();
    }

    public int working() {
        int n = 0;
        for (int i = 0; i < 6; i++)
            if (!broken[i] && (i < 2 || amounts[i] > 0))
                n++;
        return n;
    }

    private void enter(Phase next) {
        phase = next;
        age = 0;
        if (next == Phase.STOPPING) {
            warnings = 0;
            alerts.clear();
        }
        if (next == Phase.OFFLINE) {
            rotorVelocity = 0;
            rotorAngle = 0;
            key = false;
            breakers = warnings = shortage = 0;
            alerts.clear();
            core.deactivate();
            ignition.reset();
            for (var feed : feeds)
                feed.clear();
        }
    }

    public boolean canStop() {
        return phase == Phase.RUNNING && !key && working() == 6
                && StfrEmergencyRules.nominalShutdownAllowed(core.shield, core.shieldStress);
    }

    public boolean pulse() {
        if (phase == Phase.OFFLINE && key && working() == 6)
            enter(Phase.LOCKING);
        else if (phase == Phase.BREAKERS && key && breakers == 32767 && working() == 6) {
            core.beginStartup();
            enter(Phase.STARTUP);
        } else if (canStop())
            enter(Phase.STOPPING);
        else if (phase == Phase.STOPPING && key && core.exists() && age >= 20 && age <= 240)
            enter(Phase.RUNNING);
        else
            return false;
        return true;
    }

    private void inject() {
        for (int i = 0; i < 6; i++) {
            if (broken[i] || controls[i] == 0 || amounts[i] <= 0)
                continue;
            final int slot = i;
            feeds[i].tick(core, StfrFuelFeed.demand(controls[i]), fuels[i], () -> {
                if (!infinite[3])
                    amounts[slot]--;
                return 1;
            });
        }
    }

    void tick() {
        if (phase == Phase.ACCIDENT)
            return;
        ticks++;
        age++;
        generated = 0;
        rotorVelocity = switch (phase) {
            case STARTUP -> Math.min(100, Math.max(0, (age - 200) / 2)) + Math.min(200, Math.max(0, (age - 763) * 3))
                    - Math.min(200, Math.max(0, (age - 860) * 3)) + (age >= 860 ? 100 : 0);
            case RUNNING -> 100;
            case STOPPING -> age <= 465 ? 100 : 0;
            default -> 0;
        };
        rotorAngle = rotorVelocity == 0 ? 0 : rotorAngle + rotorVelocity;
        tanks.exchange(infinite[1] ? 3600000 : (int) supply[2], infinite[2] ? 84000000 : (int) supply[3],
                (int) supply[4], (int) supply[5], (int) supply[6], supply[7]);
        long budget = Math.min(supply[1], infinite[0] ? Long.MAX_VALUE : supply[0]);
        if (phase == Phase.STARTUP) {
            long used = Math.min(1000000, budget);
            budget -= used;
            if (!infinite[0])
                supply[0] -= used;
            shortage = used < 1000000 ? shortage + 1 : 0;
            if (shortage >= 20) {
                enter(core.exists() ? Phase.ACCIDENT : Phase.OFFLINE);
                return;
            }
        }
        var loop = tanks.loop;
        loop.target = controls[ControlLayout.FLOW];
        if (loop.profile != null) {
            long used = loop.advance(core.caseTemperature, phase != Phase.OFFLINE, controls[ControlLayout.HEATER] != 0,
                    budget);
            if (!infinite[0])
                supply[0] -= used;
        }
        int working = working();
        switch (phase) {
            case OFFLINE :
                core.coolOffline();
                return;
            case LOCKING :
                if (!key)
                    enter(Phase.OFFLINE);
                else if (age >= 100)
                    enter(Phase.BREAKERS);
                return;
            case BREAKERS :
                if (breakers == 32767)
                    age = 0;
                if (!key || age >= 2400)
                    enter(Phase.OFFLINE);
                return;
            case STARTUP :
                if (age >= 545)
                    core.startupShieldTick();
                if (age >= 615 && age <= 756)
                    inject();
                if (age >= 823 && age <= 860)
                    core.startupLaserClick();
                if (age < 860)
                    return;
                if (age == 860) {
                    core.ignite();
                    ignition.start();
                }
                if (age >= 1030 && ignition.phase() == StfrIgnition.Phase.CONFIRMED)
                    enter(Phase.RUNNING);
                break;
            case RUNNING :
                // Stateless variate keeps replay independent of how often the user seeks.
                if (core.caseTemperature >= StfrTurbineOverheat.CASE_THRESHOLD
                        || StfrEmergencyRules.onlineTransition(working, core.shield, core.shieldStress,
                                core.rigidityStress, new Random(ticks * 0x9E3779B97F4A7C15L).nextDouble()) != ONLINE) {
                    enter(Phase.ACCIDENT);
                    return;
                }
                break;
            case STOPPING :
                if (key && core.exists() && age >= 20 && age <= 240) {
                    enter(Phase.RUNNING);
                    break;
                }
                if (age == 465)
                    breakers = 0;
                if (age == 470) {
                    if (working < 6) {
                        enter(Phase.ACCIDENT);
                        return;
                    }
                    core.deactivate();
                    for (var feed : feeds)
                        feed.clear();
                }
                if (age >= 1140)
                    enter(Phase.OFFLINE);
                if (age > 240 || !core.exists())
                    return;
                break;
            default :
                return;
        }
        boolean direct = phase == Phase.RUNNING;
        double coverage = supply[8] / 100D;
        core.setDirectCollectionCoverage(direct && directGeneration ? coverage : 0);
        if (phase != Phase.STOPPING)
            inject();
        SimulationStep.advance(core, tanks, working, controls, coverage, false);
        if (direct) {
            generated = directGeneration ? SimulationStep.generate(core, tanks, coverage) : 0;
            if (ticks % 20 == 0)
                checkLimits();
        } else if (phase == Phase.STARTUP) {
            if (!StfrIgnitionController.failureReason(core, working).isEmpty()) {
                enter(Phase.ACCIDENT);
                return;
            }
            var cfg = CompositeRegistry.current().settings;
            ignition.tick(StfrIgnitionController.burnPower(core, CompositeRegistry.current()),
                    cfg.ignitionObservationTicks, cfg.ignitionMinimumPower, cfg.ignitionRelativeMinimum);
            if (ignition.phase() == StfrIgnition.Phase.FAILED) {
                core.forceOffline();
                key = false;
                enter(Phase.STOPPING);
            }
        }
    }

    private void checkLimits() {
        double suppression = Math.max(0, (400 - controls[ControlLayout.SUPPRESSION] * Math.min(4, working())) / 4)
                / 100D;
        var curve = ThermalCurve.compute(core.composite(), CompositeRegistry.current(), core.coreTemperature,
                core.reactionFactor, suppression, Math.min(1, core.shield / 100) * supply[8] / 100D, peak);
        peak = curve.peak();
        range = ThermalCurve.classify(curve.best(), curve.current(), peak, core.coreTemperature, Math.abs(range) == 1);
        long fuel = 0;
        for (int i = 0; i < 6; i++)
            fuel += amounts[i];
        OperatingLimits.evaluate(core, tanks.water, fuel, range, (bit, on, off, id, severity) -> {
            int mask = 1 << bit;
            if (on && (warnings & mask) == 0) {
                warnings |= mask;
                alerts.put(bit, id);
            } else if (off) {
                warnings &= ~mask;
                alerts.remove(bit);
            }
        });
    }

    // Audio uses the client clock so accelerated or slowed experiments retain the alarm cadence.
    public void alarms(long tick, BiConsumer<SoundEvent, Float> play) {
        if (phase == Phase.OFFLINE || phase == Phase.ACCIDENT)
            return;
        if (phase != Phase.RUNNING && (tick + 5) % 60 == 0) {
            play.accept(STFRSounds.ALARM_BEEP, .81f);
            play.accept(STFRSounds.ALARM_BEEP, .80f);
        }
        if (!core.exists())
            return;
        StfrOperatingWarnings.operating((sound, category, volume, pitch) -> play.accept(sound, pitch), tick, core,
                phase == Phase.RUNNING, range, Arrays.stream(amounts).sum(), working() < 6);
        if (phase == Phase.RUNNING && ProductInventory.alarmLevel(tanks.products.amount()) > 0
                && StfrReactor.phase(tick, 30, 0, 5, 10))
            play.accept(StfrSceneSounds.get("alarms.amogus"), 1f);
    }

    public Map<String, Double> values() {
        Map<String, Double> out = new LinkedHashMap<>();
        String[] names = ("TIME TICKS KEY CORE CTEMP CPRESS RPM SHIELD SSTRESS PSTRESS SPSTRESS RSTRESS MSSR "
                + "RXHE RR HTR COOL RAD CAP GEN "
                + "CFUEL CHE4 CASEHE4 CASEFUEL TEMP PRESS WATER STEAM STEAMRATE COLD HOT FLOWRATE OPEN "
                + "HEATIN HEATOUT ENERGY PRODUCTS STABS WARN RESERVE").split(" ");
        double[] data = {ticks / 20D, age, key ? 1 : 0, core.exists() ? 1 : 0, core.coreTemperature, core.pressure,
                core.rotation / 1000, core.shield, core.shieldStress, core.pressureStress, core.spinStress,
                core.rigidityStress, core.mssr, core.reactionPower, core.reactionRate, core.heatTransferRate,
                core.coolingRate, core.radiation, core.capacitor(), generated, core.coreFuel, core.coreHelium4,
                core.caseHelium4, core.caseFuel, core.caseTemperature, core.casePressure, tanks.water, tanks.steam,
                core.steamProduced, tanks.cold, tanks.hot, tanks.loop.flow(), tanks.loop.passability(),
                tanks.loop.input, tanks.loop.output, tanks.energy, tanks.products.amount(), working(),
                Integer.bitCount(warnings), supply[0]};
        for (int i = 0; i < names.length; i++)
            out.put(names[i], data[i]);
        for (int i = 0; i < controls.length; i++)
            out.put(ControlLayout.ACTIONS.get(i).toUpperCase(Locale.ROOT), (double) controls[i]);
        out.put("POWER", (double) tanks.energy);
        out.put("PERM", out.get("PERMEABILITY"));
        out.put("BRK", breakers == 32767 ? 1D : 0D);
        out.put("TURB", (double) working());
        out.put("FLEFT", (double) Arrays.stream(amounts).sum());
        out.put("FUEL", Arrays.stream(controls, 0, 6).average().orElse(0));
        out.put("RVEL", (double) rotorVelocity);
        out.put("TRPM", rotorVelocity * 1.2 / Math.PI / 2);
        out.put("CROT", core.rotation);
        out.put("SSET", (double) controls[ControlLayout.FLOW]);
        out.put("SFLOW", out.get("FLOWRATE"));
        out.put("SCOLD", out.get("COLD"));
        out.put("SHOT", out.get("HOT"));
        out.put("SOPEN", out.get("OPEN"));
        out.put("SHEAT", out.get("HEATER"));
        out.put("TIN", tanks.loop.input);
        out.put("TOUT", tanks.loop.output);
        out.put("TNET", tanks.loop.balance());
        out.put("RF", out.get("SUPPRESSION"));
        out.put("LASER", out.get("LASERS"));
        for (int i = 0; i < 6; i++)
            out.put("MB" + i, (double) amounts[i]);
        core.composite().amounts(false).forEach((id, n) -> out.put("CORE_" + id.toUpperCase(Locale.ROOT), n));
        core.composite().amounts(true).forEach((id, n) -> out.put("CASE_" + id.toUpperCase(Locale.ROOT), n));
        core.composite().reactionPower.forEach((id, n) -> out.put("RX_" + id.toUpperCase(Locale.ROOT), n));
        return out;
    }
}
