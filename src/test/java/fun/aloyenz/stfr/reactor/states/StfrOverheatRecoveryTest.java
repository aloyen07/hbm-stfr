package fun.aloyenz.stfr.reactor.states;

import static fun.aloyenz.stfr.reactor.states.StfrOverheatRecovery.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class StfrOverheatRecoveryTest {

    @Test
    void requiresEachObjectiveInOrder() {
        assertEquals(LENSES, next(LENSES, 5, true, 15));
        assertEquals(LENSES, next(LENSES, 6, false, 15));
        assertEquals(DISCONNECT, next(LENSES, 6, true, 15));
        assertEquals(DISCONNECT, next(DISCONNECT, 6, true, 0));
        assertEquals(DISCONNECT, next(DISCONNECT, 6, false, 1));
        assertEquals(BREAKERS, next(DISCONNECT, 6, false, 0));
        assertEquals(BREAKERS, next(BREAKERS, 6, false, 14));
        assertEquals(RECONNECT, next(BREAKERS, 6, false, 15));
        assertEquals(RECONNECT, next(RECONNECT, 6, false, 15));
        assertEquals(SSTB, next(RECONNECT, 6, true, 15));
        assertEquals(SSTB, next(SSTB, 6, true, 15));
    }

    @Test
    void cannotBypassBreakerStepOrKeepReadinessAfterDamage() {
        assertEquals(DISCONNECT, next(BREAKERS, 6, true, 15));
        assertEquals(DISCONNECT, next(BREAKERS, 6, true, 7));
        assertEquals(BREAKERS, next(RECONNECT, 6, false, 14));
        assertEquals(DISCONNECT, next(SSTB, 6, true, 14));
        assertEquals(RECONNECT, next(SSTB, 6, false, 15));
        for (int stage = LENSES; stage <= SSTB; stage++)
            assertEquals(LENSES, next(stage, 5, true, 15));
    }
}
