package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.autopilot.StfrPilotSafety;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.telemetry.ThermalCurve;

class StfrPilotFuelTransitionTest {

    private static final boolean LONG = System.getenv("STFR_SWAP_LONG") != null;

    @Test
    void replaceBfSbWithFourDeuteriumAndOneAntimatter() throws Exception {
        for (int am = 1; am <= (LONG ? 5 : 1); am++)
            checkTransition(am, false);
    }

    @Test
    void recoverWithHotCore() throws Exception {
        checkTransition(1, true);
    }

    private void checkTransition(int am, boolean hot) throws Exception {
        var env = new ReactorEnvironment(ReactorScenario.load("bf_sb"), MachineProfile.load(null), 0);
        var pilot = new StfrPilotController(3);
        var safety = new StfrPilotSafety();
        pilot.inventory(env.amounts, env.feeds);
        var core = env.core;
        double target = core.coreTemperature;
        long generation = 0;
        int duration = LONG ? 12000 : 1600;
        int warnings = 0;
        boolean usedAM = false;
        for (int t = -4000; t < duration; t++) {
            if (t == 0) {
                assertEquals(0, env.observation().get("warnings").intValue());
                if (hot)
                    core.coreTemperature = 85_000_000;
                // Keep the physical feed buffers from the running BF-SB reactor.
                for (int i = 1; i <= 5; i++) {
                    env.fuels[i] = i == am ? "antimatter" : "deuterium";
                    env.amounts[i] = 100000;
                    env.locked[i] = true;
                }
            }
            if (t % 10 == 0) {
                var curve = ThermalCurve.compute(core.composite(), CompositeRegistry.current(), core.coreTemperature,
                        core.reactionFactor, 1 - env.controls[6] / 100D, core.shield / 100, target);
                if (curve.peak() > 0)
                    target = curve.peak();
            }
            int now = t + 4000;
            safety.update(now, true, false, safety.resources(Arrays.stream(env.amounts).sum(), 6000, env.tanks.water,
                    core.steamBlocked, core.caseTemperature), safety.assess(core, 6));
            assertEquals(StfrPilotSafety.Stop.NONE, safety.stop());
            pilot.tick(now, core, env.fuels, env.controls, 6, target, env.tanks.loop, env.tanks, 1);
            if (t == 0)
                for (int i = 1; i <= 5; i++)
                    assertEquals(0, env.controls[i]);
            env.step(1);
            assertFalse(env.done());
            if (t < 0)
                continue;
            usedAM |= env.controls[am] > 0;
            if (t >= 1200) {
                generation += env.generated;
                if (t % 20 == 19)
                    warnings |= env.observation().get("warnings").intValue();
            }
        }
        System.out.printf("BF-SB AM=%d hot=%s HE/t=%d T=%.2fMK shield=%.1f warnings=%x controls=%s%n", am, hot,
                generation / (duration - 1200), core.coreTemperature / 1e6, core.shield, warnings,
                Arrays.toString(env.controls));
        assertTrue(usedAM);
        assertEquals(0, warnings);
        assertTrue(generation / (duration - 1200) > 4_000_000);
        assertTrue(Arrays.stream(env.controls, 1, 6).sum() > env.controls[am]);
    }
}
