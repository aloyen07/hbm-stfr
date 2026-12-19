package fun.aloyenz.stfr.client.lighting;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

final class ShadowRegionTest {

    @Test
    void changesDuringPassAreNotLostAndDistantUpdatesAreIgnored() {
        ShadowRegion region = new ShadowRegion(new BlockPos(-8, 70, 17), 16);
        assertTrue(region.begin(100, false));
        region.markBlockRangeForRenderUpdate(32, 0, 0, 47, 255, 15);
        assertFalse(region.begin(101, false));
        region.markBlockRangeForRenderUpdate(-16, 0, 16, -1, 255, 31);
        assertTrue(region.begin(101, false));
        region.notifyBlockUpdate(null, new BlockPos(-8, 86, 17), null, null, 3);
        assertTrue(region.begin(101, false));
        assertFalse(region.begin(101, false));
        assertTrue(region.begin(101, true));
        assertFalse(region.begin(120, true));
        assertTrue(region.begin(121, true));
    }
}
