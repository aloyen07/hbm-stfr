package fun.aloyenz.stfr.client.render.tile;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

final class RenderRotorPlaceholderTest {

    @Test
    void batchMatchesSeparateDrawsWithAllSixNormals() {
        List<BakedQuad> quads = new ArrayList<>();
        BufferBuilder batch = new BufferBuilder(2048);
        batch.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        for (EnumFacing side : EnumFacing.VALUES) {
            int[] data = new int[4 * DefaultVertexFormats.ITEM.getIntegerSize()];
            for (int i = 0; i < data.length; i++)
                data[i] = side.ordinal() * 100 + i;
            quads.add(new BakedQuad(data, side.ordinal() - 1, side, null, true, DefaultVertexFormats.ITEM));
        }
        RenderRotorPlaceholder.append(batch, quads);
        batch.finishDrawing();
        assertEquals(24, batch.getVertexCount());
        for (BakedQuad quad : quads) {
            BufferBuilder single = new BufferBuilder(64);
            single.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
            single.addVertexData(quad.getVertexData());
            single.putColorRGB_F4(1, 1, 1);
            var normal = quad.getFace().getDirectionVec();
            single.putNormal(normal.getX(), normal.getY(), normal.getZ());
            single.finishDrawing();
            while (single.getByteBuffer().hasRemaining())
                assertEquals(single.getByteBuffer().get(), batch.getByteBuffer().get());
        }
    }
}
