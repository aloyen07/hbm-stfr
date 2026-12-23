package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

final class StfrOverheatPulseTest {

    @Test
    void rotorBlastPeaksWithinOriginalBounds() {
        for (double tick = LIGHTNING; tick < GROWTH; tick += .125) {
            double scale = StfrOverheatPulse.radius(tick) / radius(tick);
            assertTrue(Math.abs(scale - 1) <= .090001);
        }
        assertTrue(StfrOverheatPulse.radius(LOCKOUT - 1) < radius(LOCKOUT - 1));
        assertEquals(radius(LOCKOUT) * 1.09, StfrOverheatPulse.radius(LOCKOUT), 1e-9);
        assertEquals(radius(LIGHTNING), StfrOverheatPulse.radius(LIGHTNING));
        assertEquals(radius(GROWTH), StfrOverheatPulse.radius(GROWTH));
        assertEquals(radius(FULL_SIZE), StfrOverheatPulse.radius(FULL_SIZE));
    }

    @Test
    void contractionsContinueAtUnevenIntervalsAfterBlast() {
        int previous = -1;
        Set<Integer> intervals = new HashSet<>();
        for (int tick = LOCKOUT + 1; tick < GROWTH; tick++) {
            double size = StfrOverheatPulse.radius(tick);
            if (size >= StfrOverheatPulse.radius(tick - 1) || size >= StfrOverheatPulse.radius(tick + 1))
                continue;
            if (previous >= 0)
                intervals.add(tick - previous);
            previous = tick;
        }
        assertTrue(intervals.size() > 1);
    }
}
