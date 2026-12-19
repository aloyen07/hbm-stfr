package fun.aloyenz.stfr.tile.fluid;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class StfrMagneticFillingTest {

    @Test
    void magneticFillerCapsTotalContentsAtSixteenBuckets() {
        assertEquals(16_000, StfrCapsuleFilling.capacity(true, 100_000));
        assertEquals(16_000, StfrCapsuleFilling.capacity(true, 16_000));
        assertEquals(100_000, StfrCapsuleFilling.capacity(false, 100_000));
        assertEquals(16_000, StfrCapsuleFilling.capacity(false, 16_000));
        assertEquals(500,
                StfrCapsuleFilling.amount(15_500, StfrCapsuleFilling.capacity(true, 100_000), 16_000, 16_000));
        assertEquals(0, StfrCapsuleFilling.amount(40_000, StfrCapsuleFilling.capacity(true, 100_000), 16_000, 16_000));
    }

    @Test
    void antimatterRequiresBothMagneticMachineAndCapsule() {
        for (boolean filler : new boolean[]{false, true})
            for (boolean capsule : new boolean[]{false, true}) {
                assertFalse(StfrCapsuleFilling.unsafe(filler, capsule, false));
                assertEquals(!(filler && capsule), StfrCapsuleFilling.unsafe(filler, capsule, true));
            }
    }

    @Test
    void directWaterFillingRequiresNoNitrogen() {
        assertEquals(1000, StfrCapsuleFilling.amount(0, 16_000, 1000, 1000));
        assertEquals(0, StfrCapsuleFilling.waterAmount(0, 100_000, 1000, 0));
    }
}
