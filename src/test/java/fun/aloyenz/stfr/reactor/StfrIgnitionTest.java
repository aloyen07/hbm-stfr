package fun.aloyenz.stfr.reactor;

import static org.junit.jupiter.api.Assertions.*;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.control.StfrIgnition;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;
import fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest;

class StfrIgnitionTest {

    @Test
    void incompatibleMixtureNeverShowsCoreAndFailsAfterThreeSeconds() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int tick = 0; tick < 60; tick++) {
            state.tick(0, 60, .01, .1);
            assertEquals(0, state.opacity());
            if (tick < 59)
                assertEquals(StfrIgnition.Phase.OBSERVING, state.phase());
        }
        assertEquals(StfrIgnition.Phase.FAILED, state.phase());
    }

    @Test
    void dyingReactionFadesContinuouslyAndEndsWithAnInvisibleCore() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 10; i++)
            state.tick(10, 60, .01, .1);
        assertEquals(1, state.opacity(), 1E-9);
        double previous = state.opacity();
        for (int i = 0; i < 70; i++) {
            state.tick(i < 25 ? 10 * Math.exp(-i * .3) : 0, 60, .01, .1);
            assertTrue(state.opacity() <= previous + 1E-9);
            assertTrue(previous - state.opacity() <= .080000001);
            previous = state.opacity();
        }
        assertEquals(StfrIgnition.Phase.FAILED, state.phase());
        assertEquals(0, state.opacity());
    }

    @Test
    void sustainedReactionConfirmsWithoutPredictingFutureBehavior() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 60; i++)
            state.tick(2, 60, .01, .1);
        assertEquals(StfrIgnition.Phase.CONFIRMED, state.phase());
        assertEquals(1, state.opacity(), 1E-9);
    }

    @Test
    void abruptLateCollapseFinishesFadingBeforeFailureTransition() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 59; i++)
            state.tick(10, 60, .01, .1);
        state.tick(0, 60, .01, .1);
        assertEquals(StfrIgnition.Phase.FADING, state.phase());
        assertTrue(state.opacity() > 0);
        for (int i = 0; i < 30; i++) {
            state.tick(0, 60, .01, .1);
            if (state.phase() == StfrIgnition.Phase.FAILED)
                assertEquals(0, state.opacity());
        }
        assertEquals(StfrIgnition.Phase.FAILED, state.phase());
    }

    @Test
    void saveAndReloadDoesNotRestartObservationOrRestoreOpacity() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 40; i++)
            state.tick(3, 60, .01, .1);
        StfrIgnition restored = new StfrIgnition();
        restored.read(state.write());
        assertEquals(state.opacity(), restored.opacity());
        for (int i = 0; i < 20; i++)
            restored.tick(3, 60, .01, .1);
        assertEquals(StfrIgnition.Phase.CONFIRMED, restored.phase());
    }

    @Test
    void aReactionThatStartsAtTheEndOfObservationIsAccepted() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 59; i++)
            state.tick(0, 60, .01, .1);
        state.tick(1, 60, .01, .1);
        assertEquals(StfrIgnition.Phase.CONFIRMED, state.phase());
    }

    @Test
    void pureHeliumThroughCapsuleFeedCannotGenerateDeuteriumOrIgnite() {
        FluidType previousWater = Fluids.WATER;
        try {
            Fluids.WATER = new FluidType("TEST_HELIUM_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            StfrCoreSimulation core = new StfrCoreSimulation();
            core.beginStartup();
            StfrFuelFeed feed = new StfrFuelFeed();
            for (int i = 0; i < 142; i++)
                feed.tick(core, .24, "helium4", () -> 1);
            for (int i = 0; i < 38; i++)
                core.startupLaserClick();
            core.ignite();
            StfrIgnition ignition = new StfrIgnition();
            ignition.start();
            for (int i = 0; i < 60; i++) {
                feed.tick(core, .24, "helium4", () -> 1);
                core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 100, 0, 0, 0, 0, 0, false, 1);
                assertEquals(0, core.amount("deuterium", false));
                assertEquals(0, core.amount("deuterium", true));
                assertEquals(0, core.reactionPower());
                ignition.tick(core.reactionPower(), 60, .01, .1);
            }
            assertEquals(StfrIgnition.Phase.FAILED, ignition.phase());
            assertEquals(0, ignition.opacity());
        } finally {
            Fluids.WATER = previousWater;
        }
    }

    @Test
    void purgingMeteringRemaindersPreventsPreviousFuelFromEnteringNextCharge() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        StfrFuelFeed feed = new StfrFuelFeed();
        feed.tick(core, .24, "deuterium", () -> 1);
        StfrFuelFeed restored = new StfrFuelFeed();
        restored.read(feed.write());
        assertEquals(.76, restored.storedMb(), 1E-12);
        StfrCoreSimulation unpurged = new StfrCoreSimulation();
        unpurged.beginStartup();
        restored.tick(unpurged, .24, "helium4", () -> 1);
        assertTrue(unpurged.amount("deuterium", false) > 0);
        restored.read(feed.write());
        core.deactivate();
        restored.clear();
        core.beginStartup();
        restored.tick(core, .24, "helium4", () -> 1);
        assertEquals(0, core.amount("deuterium", false));
        assertTrue(core.amount("helium4", false) > 0);
    }

    @Test
    void decliningButStillBurningReactionIsNotRejectedAgainstItsInitialPeak() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        state.tick(7150, 60, .01, .1);
        for (int i = 1; i < 60; i++)
            state.tick(650, 60, .01, .1);
        assertEquals(StfrIgnition.Phase.CONFIRMED, state.phase());
        assertTrue(state.opacity() > 0);
    }

    @Test
    void zeroPowerDoesNotIgniteEvenWhenTheConfiguredMinimumIsZero() {
        StfrIgnition state = new StfrIgnition();
        state.start();
        for (int i = 0; i < 60; i++)
            state.tick(0, 60, 0, .1);
        assertEquals(StfrIgnition.Phase.FAILED, state.phase());
    }
}
