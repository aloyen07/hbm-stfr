package fun.aloyenz.stfr.reactor.states;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;

import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.effects.StfrSteamJets;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline;
import fun.aloyenz.stfr.sound.StfrVoiceCatalog;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class StfrTurbineOverheatTest {

    @Test
    void ventAndChargeLeadIntoFalseRecovery() {
        assertEquals(20, VENT - VENT_WARNING);
        assertEquals(90, VENT_END - VENT);
        assertTrue(VENT_END < ANALYSIS);
        assertEquals(135, NOMINAL - MOTOR_CHARGE);
        assertEquals(120, NOMINAL - ELECTRIC_CHARGE);
        assertTrue(backgroundVibration(NOMINAL - 48) < backgroundVibration(NOMINAL - 24));
        assertTrue(backgroundVibration(NOMINAL - 24) < backgroundVibration(NOMINAL - 1));
        assertEquals(0, backgroundVibration(NOMINAL));
    }

    @Test
    void steamSpreadsInBothPlanesInsideOutletCone() {
        Random random = new Random(19);
        Vec3d normal = new Vec3d(1, 0, 0);
        Vec3d axis = new Vec3d(0, 1, 0);
        Vec3d tangent = normal.crossProduct(axis);
        int quadrants = 0;
        for (int i = 0; i < 512; i++) {
            Vec3d jet = StfrSteamJets.ventDirection(normal, axis, tangent, random);
            assertEquals(1, jet.length(), 1e-6);
            assertTrue(jet.x >= Math.cos(Math.toRadians(15)));
            quadrants |= 1 << ((jet.y > 0 ? 1 : 0) + (jet.z > 0 ? 2 : 0));
        }
        assertEquals(15, quadrants);
    }

    @Test
    void dischargeAndFalseRecoveryFollowMusic() {
        assertTrue(nominal(2108));
        assertTrue(canRecover(2200));
        assertFalse(nominal(2300));
        for (int seed = 0; seed < 128; seed++) {
            assertEquals(1, Integer.bitCount(arcMask(seed, 1340)));
            int mask = arcMask(seed, 2300);
            assertTrue(Integer.bitCount(mask) >= 2 && Integer.bitCount(mask) <= 5);
            assertEquals(mask, arcMask(seed, 2270));
            assertEquals(mask, arcMask(seed, 2349));
            assertEquals(0, arcMask(seed, 2350));
        }
    }

    @Test
    void recoveryClosesBeforeDetonationAndAnnouncedCountdownsAreExact() {
        assertFalse(canRecover(763));
        assertTrue(canRecover(764));
        assertTrue(canRecover(3259));
        assertFalse(canRecover(3260));
        assertEquals(120, countdownSeconds(LOCKOUT - 2400));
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
        assertEquals(0, rotorSpeed(120, 100));
        assertEquals(35, rotorSpeed(657, 100));
        assertEquals(35, rotorSpeed(763, 100));
        assertEquals(600, rotorSpeed(769, 100));
        assertEquals(0, rotorSpeed(3260, 100));
        assertTrue(backgroundVibration(LOCKOUT) > 0);
        assertTrue(backgroundVibration(FULL_SIZE) > backgroundVibration(DEBRIS));
        assertEquals(4, radius(3540) * 2);
        assertEquals(10, radius(3836) * 2);
        assertEquals(StfrStructureTemplate.SIZE, radius(4028) * 2);
    }

    @Test
    void sirenFollowsIrreversibleGrowthAndEndsAtDetonation() {
        assertEquals(GROWTH, SIREN);
        int repeats = 0;
        for (int tick = 0; tick <= DETONATION + 253; tick++) {
            if (!sirenDue(tick))
                continue;
            assertEquals(SIREN + repeats * 253, tick);
            repeats++;
        }
        assertEquals(4, repeats);
        assertEquals(4220, DETONATION);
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
        for (String id : new String[]{"arc", "vent", "analysis", "emp", "nominal", "relapse", "lockout_120"}) {
            assertTrue(StfrVoiceCatalog.contains(key + id));
            for (String language : new String[]{"ru", "en"})
                assertNotNull(getClass().getResource(
                        "/assets/hbmstfr/sounds/voice/" + language + "/scene.turbine_overheat." + id + ".ogg"));
        }
        assertFalse(StfrVoiceCatalog.contains(key + "instructions"));
    }
}
