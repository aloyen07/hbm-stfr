package fun.aloyenz.stfr.reactor;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StfrProductAlarmTest {

    @Test
    void alarmStartsAtNinetyPercentAndKeepsCadenceAtFull() {
        StfrProductAlarm alarm = new StfrProductAlarm();
        assertFalse(alarm.advance(539999));
        for (int tick = 0; tick < 60; tick++)
            assertEquals(tick % 30 == 0 || tick % 30 == 5 || tick % 30 == 10, alarm.advance(tick < 7 ? 540000 : 600000),
                    "tick " + tick);
        assertFalse(alarm.advance(539999));
        assertTrue(alarm.advance(540000));
        assertEquals(2, StfrProductAlarm.level(600000));
    }
}
