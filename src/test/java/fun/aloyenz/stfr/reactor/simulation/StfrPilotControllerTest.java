package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.autopilot.StfrPilotSafety.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.autopilot.StfrAutopilot;
import fun.aloyenz.stfr.reactor.autopilot.StfrPilotSafety;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.telemetry.ThermalCurve;

class StfrPilotControllerTest {

    @Test
    void reserve() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        var s = sim.state;
        var c = s.core();
        var pilot = new StfrPilotController(3);
        var tanks = s.simulationTanks();
        pilot.inventory(s.amounts, null);
        c.rotation = 92000000;
        c.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        s.load(2, "balefire", 100000);
        s.load(3, "balefire", 100000);
        double target = c.coreTemperature;
        int before = 0;
        boolean started = false;
        for (int t = 0; t < 7000; t++) {
            if (t == 4000) {
                before = s.controls[4] + s.controls[5];
                assertTrue(before < s.controls[2] + s.controls[3]);
                s.amounts[2] = s.amounts[3] = 40;
            }
            if (t % 20 == 0) {
                var curve = ThermalCurve.compute(c.composite(), CompositeRegistry.current(), c.coreTemperature,
                        c.reactionFactor, 1 - s.controls[6] / 100D, 1, target);
                if (curve.peak() > 0)
                    target = curve.peak();
            }
            pilot.tick(t, c, s.fuels, s.controls, s.working(), target, tanks.loop, tanks, 1);
            s.tick();
            if (t >= 4000 && s.amounts[2] > 0 && s.amounts[3] > 0 && s.controls[4] + s.controls[5] > before)
                started = true;
            assertEquals(BookSimulation.Phase.RUNNING, s.phase);
        }
        assertTrue(started, "Reserve must ramp up before BF runs out");
        assertEquals(0, s.amounts[2] + s.amounts[3]);
        assertTrue(s.generated > 0);
        assertEquals(0, s.warnings);
    }

    @Test
    void injectionGate() {
        String[] initial = {null, null, "deuterium", "deuterium", "deuterium", "deuterium"};
        for (int level = 1; level <= 3; level++) {
            var pilot = new StfrPilotController(level);
            pilot.initialize(initial);
            assertEquals(level == 1 ? 100 : 0, pilot.allow(3, "antimatter", 100));
            assertEquals(70, pilot.allow(4, "deuterium", 70));
            assertEquals(level == 1 ? 100 : 0, pilot.allow(3, "balefire", 100));
            assertEquals(level == 1 ? 100 : 0, pilot.allow(5, "tritium", 100));
            assertEquals(level == 1 ? 100 : 0, pilot.allow(3, "antimatter", 100));
        }
    }

    @Test
    void suddenReplacement() {
        for (int level = 2; level <= 3; level++)
            for (String fuel : new String[]{"antimatter", "antischrabidium", "balefire"}) {
                var sim = new BookTimeline(new SteamRecipe(1, 100));
                assertTrue(sim.fastStart());
                var s = sim.state;
                var c = s.core();
                var pilot = new StfrPilotController(level);
                var tanks = s.simulationTanks();
                pilot.inventory(s.amounts, s.simulationFeeds());
                c.rotation = 92000000;
                c.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
                double target = c.coreTemperature;
                int max = 0;
                for (int t = 0; t < 3000; t++) {
                    if (t == 1803) {
                        s.controls[2] = 100;
                        s.fuels[2] = fuel; // Retain the metered remainder, as in a physical slot.
                        s.amounts[2] = 100000;
                    }
                    if (t % 20 == 0) {
                        var curve = ThermalCurve.compute(c.composite(), CompositeRegistry.current(), c.coreTemperature,
                                c.reactionFactor, 1 - s.controls[6] / 100D, 1, target);
                        if (curve.peak() > 0)
                            target = curve.peak();
                    }
                    pilot.tick(t, c, s.fuels, s.controls, s.working(), target, tanks.loop, tanks, 1);
                    if (t >= 1803) {
                        if (t < 1810)
                            assertEquals(0, s.controls[2]);
                        max = Math.max(max, s.controls[2]);
                        assertTrue(s.controls[3] + s.controls[4] + s.controls[5] > 0);
                    }
                    s.tick();
                    assertEquals(BookSimulation.Phase.RUNNING, s.phase, fuel + " t=" + t);
                    assertTrue(c.shield > 75 && c.caseTemperature < 940, fuel + " t=" + t);
                }
                if (fuel.equals("antimatter"))
                    assertTrue(max > 0 && max < 100);
                if (fuel.equals("antischrabidium"))
                    assertEquals(0, max);
                assertEquals(0, s.warnings);
                System.out.println("Swap L" + level + " " + fuel + " max=" + max + " " + Arrays.toString(s.controls)
                        + " HE=" + s.generated + " warn=" + s.warnings);
            }
    }

    @Test
    void resourceStopCanRecoverWithoutPanic() {
        var s = new StfrPilotSafety();
        assertTrue(s.resources(6000, 6000, 3600000, false, 300));
        assertTrue(s.resources(9000, 6000, 200000, false, 300));
        for (int i = 0; i < 199; i++)
            assertFalse(s.resources(9000, 6000, 3600000, true, 910));
        assertTrue(s.resources(9000, 6000, 3600000, true, 910));
        s.update(200, false, false, true, Danger.NONE);
        assertTrue(s.unloading(200));
        s.update(201, false, false, s.resources(9000, 6000, 3600000, false, 910), Danger.NONE);
        assertFalse(s.unloading(201));
        assertFalse(s.beep(201));
    }

    @Test
    void riskAndStabilization() {
        var s = new StfrPilotSafety();
        var c = new StfrCoreSimulation();
        c.pressure = 3400000;
        c.shield = 100;
        assertEquals(Danger.NONE, s.assess(c, 6));
        c.shieldStress = 105;
        assertEquals(Danger.SECTION, s.assess(c, 5));
        c.shield = 23;
        assertEquals(Danger.SHIELD, s.assess(c, 6));
        c.caseTemperature = 1000;
        assertEquals(Danger.HEAT, s.assess(c, 6));
        for (int i = 0; i < 199; i++)
            assertFalse(s.stable(true));
        assertFalse(s.stable(false));
        for (int i = 0; i < 199; i++)
            assertFalse(s.stable(true));
        assertTrue(s.stable(true));
    }

    @Test
    void unloadCompositeShield() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        var r = new StfrPhysicsAcceptanceTest.PilotControls();
        var c = r.core;
        c.read(sim.state.core().write());
        c.rotation = 110000000;
        c.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        c.shieldStress = 75;
        for (int t = 0; t < 1200; t++) {
            if (StfrAutopilot.calmForShutdown(r, 3, t, false)) {
                assertTrue(t > 0 && c.shield >= 60 && c.shieldStress <= 20);
                return;
            }
            c.injectPhysicalFraction("deuterium", 4 * StfrFuelFeed.demand(r.fuel));
            c.tick(sim.state.simulationTanks(), 6, 0, r.suppression, r.offset, r.permeability, r.lasers, r.vent, true,
                    1, false);
        }
        fail("Shield stress " + c.shieldStress + ", pressure " + c.pressure + ", rotation " + c.rotation);
    }

    @Test
    void panicCanBeCancelledUntilShutdown() {
        var s = new StfrPilotSafety();
        s.update(20, false, false, false, Danger.SHIELD);
        assertEquals(Stop.NONE, s.stop());
        s.update(21, true, false, false, Danger.HEAT);
        assertTrue(s.announceTransition(21));
        assertFalse(s.announceTransition(22));
        for (int t = 21; t <= 125; t++) {
            s.update(t, true, false, false, Danger.HEAT);
            assertEquals(t >= 121, s.unloading(t));
            assertEquals((t - 21) % 23 == 0, s.beep(t));
        }
        s.update(126, true, false, false, Danger.NONE);
        assertFalse(s.unloading(126));
        s.update(127, true, false, false, Danger.SHIELD);
        s.update(128, false, false, false, Danger.SHIELD);
        assertEquals(Stop.NONE, s.stop());
        s.update(129, false, false, true, Danger.SHIELD);
        assertEquals(Stop.RESOURCES, s.stop());
        s.update(130, false, true, true, Danger.SHIELD);
        assertEquals(Stop.MANUAL, s.stop());
    }

    @Test
    void mixtureChangeAndSpinDisturbance() {
        run(3, "switch", System.getenv("STFR_HOUR") != null ? 75600 : 5000);
    }

    @Test
    void mixtures() {
        for (int level = 1; level <= 3; level++)
            for (String mix : new String[]{"deuterium", "tritium", "helium3"})
                run(level, mix, Boolean.getBoolean("ap.hour") || System.getenv("STFR_HOUR") != null ? 75600 : 5000);
    }

    private void run(int level, String mix, int duration) {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        var s = sim.state;
        var c = s.core();
        var pilot = new StfrPilotController(level);
        var tanks = s.simulationTanks();
        pilot.inventory(s.amounts, null);
        c.rotation = 92000000;
        c.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        boolean switching = mix.equals("switch");
        if (!switching) {
            s.load(2, mix, 100000);
            s.load(3, mix, 100000);
        }
        double target = c.coreTemperature;
        long generation = 0, start = System.nanoTime();
        int warmup = switching ? 3600 : (4 - level) * 1200;
        int warnings = 0;
        for (int i = 0; i < duration; i++) {
            if (switching && i == 2017)
                assertTrue(s.controls[2] > 0);
            if (switching && i == 2018) {
                s.load(2, "tritium", 100000);
                s.load(3, "tritium", 100000);
                c.rotation = 79000000;
            }
            if (i % 20 == 0) {
                var curve = ThermalCurve.compute(c.composite(), CompositeRegistry.current(), c.coreTemperature,
                        c.reactionFactor, 1 - s.controls[6] / 100D, 1, target);
                if (curve.peak() > 0)
                    target = curve.peak();
            }
            pilot.tick(i, c, s.fuels, s.controls, s.working(), target, tanks.loop, tanks, s.supply[8] / 100D);
            s.tick();
            if (i >= warmup) {
                generation += s.generated;
                warnings |= s.warnings;
            }
            if (i == warmup - 1 || i == duration - 1 || s.phase != BookSimulation.Phase.RUNNING)
                System.out.printf("L%d %s t=%d %s %.1f/%.1fMK %.2fMPa %.1fk %.0fC %.1fshield %s HE=%d warn=%x/%x%n",
                        level, mix, i, s.phase, c.coreTemperature / 1e6, target / 1e6, c.pressure / 1e6,
                        c.rotation / 1e6, c.caseTemperature, c.shield, Arrays.toString(s.controls),
                        generation / (duration - warmup), warnings, s.warnings);
            assertEquals(BookSimulation.Phase.RUNNING, s.phase);
        }
        assertEquals(0, warnings, "L" + level + " " + mix);
        assertTrue(generation > 0);
        System.out.println("runtime ms " + (System.nanoTime() - start) / 1000000);
    }
}
