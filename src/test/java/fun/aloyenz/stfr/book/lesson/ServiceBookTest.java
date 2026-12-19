package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ServiceBookTest {

    @Test
    void fifthHitCompletesRepair() {
        assertEquals(0, MaintenanceLesson.repairs(0));
        assertEquals(4, MaintenanceLesson.repairs(99));
        assertEquals(5, MaintenanceLesson.repairs(100));
        assertEquals(5, MaintenanceLesson.repairs(200));
    }

    @Test
    void capsuleMustFinishMovingBeforeNextAction() {
        CapsuleExchange swap = new CapsuleExchange();
        assertTrue(swap.online());
        swap.advance();
        assertFalse(swap.online());
        swap.advance();
        for (int i = 0; i < 32; i++)
            swap.tick();
        swap.advance();
        assertEquals(CapsuleExchange.Phase.OUT, swap.phase);
        swap.tick();
        assertEquals(CapsuleExchange.Phase.EMPTY, swap.phase);
        swap.advance();
        for (int i = 0; i < 33; i++)
            swap.tick();
        assertFalse(swap.online());
        assertEquals(CapsuleExchange.Phase.SEATED, swap.phase);
        swap.advance();
        assertTrue(swap.online());
    }

    @Test
    void blendChangesGraduallyAndTemperatureLags() {
        var blend = new RefuelLesson.Blend();
        for (int i = 0; i < 50; i++)
            blend.tick(60, 40);
        assertTrue(blend.t > 0 && blend.t < .4);
        assertTrue(blend.power[49] > blend.temp[49]);
        double last = blend.t;
        blend.tick(0, 0);
        assertEquals(last, blend.t);
        blend.reset();
        assertEquals(0, blend.t);
    }
}
