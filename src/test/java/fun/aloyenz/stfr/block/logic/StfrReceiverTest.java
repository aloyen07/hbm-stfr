package fun.aloyenz.stfr.block.logic;

import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

final class StfrReceiverTest {

    @Test
    void poweredReceiverSupportsWallMonitorsOnAllFourSides() {
        Bootstrap.register();
        var receiver = new BlockLogicDevice("test_receiver", BlockLogicDevice.Kind.RECEIVER, null).getDefaultState();
        assertTrue(receiver.canProvidePower());
        for (EnumFacing side : EnumFacing.HORIZONTALS)
            assertTrue(receiver.isSideSolid(null, BlockPos.ORIGIN, side), side.getName());
    }
}
