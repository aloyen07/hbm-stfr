package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.book.lesson.ReactorIllustration.change;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReactorBookCycleTest {

    @Test
    void readingsRiseHoldReturnAndRepeat() {
        for (int start : new int[]{0, 240, 480}) {
            assertEquals(0f, change(start));
            assertEquals(.5f, change(start + 50));
            assertEquals(1f, change(start + 100));
            assertEquals(1f, change(start + 120));
            assertEquals(.5f, change(start + 170));
            assertEquals(0f, change(start + 220));
            assertEquals(0f, change(start + 239.5f));
            for (int tick = 0; tick <= 100; tick++) {
                assertEquals(change(start + tick), change(start + 220 - tick));
            }
        }
    }

    @Test
    void shieldWeakensOnlyDuringOverload() {
        for (int tick = 0; tick < 240; tick++) {
            double delta = ReactorIllustration.shieldStrength(tick + 1) - ReactorIllustration.shieldStrength(tick);
            int load = ReactorIllustration.shieldLoad(change(tick + .5f));
            assertEquals(load >= 100 ? -1 : tick < 50 ? 0 : 1, Double.compare(delta, 0));
        }
        assertEquals(120, ReactorIllustration.shieldLoad(change(110)));
        assertEquals(100, ReactorIllustration.shieldStrength(240));
    }
}
