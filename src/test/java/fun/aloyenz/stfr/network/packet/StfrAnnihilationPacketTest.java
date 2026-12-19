package fun.aloyenz.stfr.network.packet;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.Unpooled;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

class StfrAnnihilationPacketTest {

    @Test
    void burstCountSurvivesRoundTripAndOrdinaryFlashClearsIt() {
        var wire = Unpooled.buffer();
        var copy = Unpooled.buffer();
        try {
            var decoded = new StfrCoreFlashPacket();
            for (int count : new int[]{2, 6, 100, 0}) {
                wire.clear();
                copy.clear();
                var packet = count == 0
                        ? new StfrCoreFlashPacket(0, BlockPos.ORIGIN)
                        : StfrCoreFlashPacket.annihilationPacket(0, BlockPos.ORIGIN, count);
                packet.toBytes(wire);
                decoded.fromBytes(wire.duplicate());
                decoded.toBytes(copy);
                assertEquals(wire, copy);
                if (count > 0)
                    assertEquals(Math.min(count, 12), copy.getUnsignedByte(copy.writerIndex() - 1));
            }
        } finally {
            wire.release();
            copy.release();
        }
    }
}
