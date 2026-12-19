package fun.aloyenz.stfr.reactor.effects;

import static fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class StfrVaporizingTest {

    @Test
    void steamFrontSlowsAndLosesEnergy() {
        double previous = Double.MAX_VALUE;
        for (int age = 0; age < StfrSteamJets.LIFE; age++) {
            double speed = StfrSteamJets.distance(age + 1) - StfrSteamJets.distance(age);
            assertTrue(speed > 0 && speed < previous);
            previous = speed;
            float damage = StfrSteamJets.damage(age, false);
            assertTrue(damage >= 4 && damage <= 8);
            assertTrue(StfrSteamJets.damage(age, true) < damage * .2);
        }
        assertEquals(50, StfrSteamJets.distance(StfrSteamJets.LIFE));
    }

    @Test
    void beamsPrecedeTheShieldAndSteamPersistsThroughRotorLoss() {
        assertEquals(17.15, STEAM / 20D);
        for (int tick = 0; tick <= BEAMS_RED; tick++) {
            assertEquals(0, formation(tick));
            assertEquals(0, light(tick));
        }
        assertEquals(1, formation(STEAM));
        assertTrue(StfrSteamJets.count(PURGE) > 0);
        assertTrue(StfrSteamJets.count(COLLAPSE) > 0);
        for (int tick = SHIELD_END; tick < IMPACT; tick++) {
            assertEquals(.5, coreRadius(tick), 1e-6);
            assertEquals(0, light(tick));
        }
        for (int tick = IMPACT; tick < END; tick++) {
            assertEquals(0, coreRadius(tick));
            assertEquals(0, light(tick));
            assertTrue(afterglow(tick) > 0);
        }
    }

    @Test
    void foregroundClearsBeforeCollapseWhileJetsStayActive() {
        assertEquals(0, steamClearance(COLLAPSE - 32));
        assertEquals(.5, steamClearance(COLLAPSE - 16));
        for (int tick = COLLAPSE; tick < SHIELD_END; tick++) {
            assertEquals(1, steamClearance(tick));
            assertTrue(StfrSteamJets.count(tick) > 0);
        }
    }

    @Test
    void jetsAndBreaksFollowTheSceneClock() {
        int breaks = 0;
        for (int tick = 0; tick <= END; tick++) {
            if (disruption(tick) == 1)
                breaks++;
            int count = StfrSteamJets.count(tick);
            assertEquals(tick >= STEAM && tick < SHIELD_END, count > 0);
            for (int i = 0; i < count; i++)
                assertEquals(1, StfrSteamJets.direction(tick, i).length(), 1e-6);
        }
        assertEquals(6, breaks);
        assertEquals(0, light(IMPACT - 1));
        assertEquals(0, light(IMPACT));
        assertTrue(afterglow(IMPACT) > afterglow(MUSIC_END));
        assertEquals(400, END - MUSIC_END);
        assertEquals(0, afterglow(IMPACT - 1));
        for (int tick = IMPACT; tick < END; tick++)
            assertTrue(afterglow(tick) > afterglow(tick + 1));
        assertEquals(0, light(END));
    }
}
