package fun.aloyenz.stfr.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.client.StfrMusicStart.Action;

class StfrMusicStartTest {

    @Test
    void retriesInactiveSourceThreeTimesThenStops() {
        StfrMusicStart start = new StfrMusicStart();
        for (int attempt = 1; attempt <= 4; attempt++) {
            assertEquals(attempt, start.attempt());
            assertEquals(Action.WAIT, start.tick(false, false));
            assertEquals(Action.WAIT, start.tick(false, false));
            assertEquals(attempt < 4 ? Action.RETRY : Action.FAILED, start.tick(false, false));
        }
    }

    @Test
    void preloadingHasHalfASecondToMakeProgress() {
        StfrMusicStart start = new StfrMusicStart();
        for (int tick = 1; tick < 10; tick++) {
            assertEquals(tick >= 3, start.needsProgressCheck());
            assertEquals(Action.WAIT, start.tick(true, false));
        }
        assertEquals(Action.RETRY, start.tick(true, false));
        assertFalse(start.needsProgressCheck());
        assertEquals(2, start.attempt());
    }

    @Test
    void confirmedTrackDoesNotRestartAfterEnding() {
        StfrMusicStart start = new StfrMusicStart();
        assertEquals(Action.WAIT, start.tick(false, false));
        assertEquals(Action.WAIT, start.tick(true, false));
        assertEquals(Action.CONFIRMED, start.tick(true, true));
        assertFalse(start.needsProgressCheck());
        for (int tick = 0; tick < 100; tick++)
            assertEquals(Action.WAIT, start.tick(true, false));
        assertEquals(Action.FINISHED, start.tick(false, false));
        assertEquals(1, start.attempt());
    }
}
