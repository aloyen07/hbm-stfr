package fun.aloyenz.stfr.reactor.states;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline;
import fun.aloyenz.stfr.sound.StfrVoiceCatalog;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class StfrTurbineOverheatTest {

    @Test
    void recoveryClosesBeforeDetonationAndAnnouncedCountdownsAreExact() {
        assertFalse(canRecover(779));
        assertTrue(canRecover(780));
        assertTrue(canRecover(2860));
        assertFalse(canRecover(2861));
        assertEquals(0, countdownSeconds(LOCKOUT - 2400));
        assertEquals(90, countdownSeconds(LOCKOUT - 1800));
        assertEquals(60, countdownSeconds(LOCKOUT - 1200));
        assertEquals(30, countdownSeconds(LOCKOUT - 600));
        assertEquals(0, countdownSeconds(LOCKOUT - 599));
        assertEquals(0, countdownSeconds(LOCKOUT));
        assertFalse(reserveBeams(RESERVE - 1));
        assertTrue(reserveBeams(RESERVE));
        assertFalse(reserveBeams(LOCKOUT));
        assertEquals(DETONATION, StfrEmergencyTimeline.deadline(RunState.TURBINE_OVERHEAT));
    }

    @Test
    void rotorAndCoreAnimationReachTheScheduledBoundaries() {
        assertEquals(100, rotorSpeed(0, 100));
        assertEquals(0, rotorSpeed(125, 100));
        assertEquals(35, rotorSpeed(657, 100));
        assertEquals(35, rotorSpeed(779, 100));
        assertEquals(600, rotorSpeed(785, 100));
        assertEquals(0, rotorSpeed(2861, 100));
        assertTrue(backgroundVibration(LOCKOUT) > 0);
        assertTrue(backgroundVibration(FULL_SIZE) > backgroundVibration(DEBRIS));
        assertEquals(4, radius(3270) * 2);
        assertEquals(10, radius(3664) * 2);
        assertEquals(StfrStructureTemplate.SIZE, radius(3900) * 2);
    }

    @Test
    void sirenFollowsIrreversibleGrowthAndEndsAtDetonation() {
        assertTrue(SIREN >= GROWTH + 120);
        int repeats = 0;
        for (int tick = 0; tick <= DETONATION + 253; tick++) {
            if (!sirenDue(tick))
                continue;
            assertEquals(SIREN + repeats * 253, tick);
            repeats++;
        }
        assertEquals(3, repeats);
        assertEquals(DETONATION, SIREN + repeats * 253);
    }

    @Test
    void vaporizationKeepsRotorsUntilTheirIndividualBreaks() {
        assertEquals(MAX_SPEED, rotorSpeed(LOCKOUT - 1, 0));
        int remaining = 6;
        for (int tick : new int[]{686, 761, 825, 868, 911, 943}) {
            assertEquals(remaining, StfrCoreVaporizingState.remainingRotors(tick - .01));
            assertEquals(--remaining, StfrCoreVaporizingState.remainingRotors(tick));
        }
    }

    @Test
    void countdownHasLocalizedAudioAndRecoveryInstructionsAreTextOnly() {
        String key = "message.hbmstfr.scene.turbine_overheat.";
        assertTrue(StfrVoiceCatalog.contains(key + "lockout_60"));
        assertEquals("ru", StfrVoiceCatalog.languageFor(key + "lockout_60", "ru_ru"));
        assertEquals("en", StfrVoiceCatalog.languageFor(key + "lockout_60", "en_us"));
        for (String language : new String[]{"ru", "en"})
            assertNotNull(getClass().getResource(
                    "/assets/hbmstfr/sounds/voice/" + language + "/scene.turbine_overheat.lockout_60.ogg"));
        assertFalse(StfrVoiceCatalog.contains(key + "instructions"));
    }
}
