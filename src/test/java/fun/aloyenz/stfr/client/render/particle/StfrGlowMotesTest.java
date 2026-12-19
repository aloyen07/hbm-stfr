package fun.aloyenz.stfr.client.render.particle;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

final class StfrGlowMotesTest {

    @Test
    void bulkUploadPreservesTriangleOrderPositionsAndGradientBytes() {
        BufferBuilder reference = new BufferBuilder(2048);
        BufferBuilder batch = new BufferBuilder(2048);
        reference.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        batch.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (double radius : new double[]{.045, .12, 1.75}) {
            StfrGlowMotes.append(batch, 0, 0, -1.5, radius, .78F, .92F, 1F, .63F);
            for (int i = 0; i < 12; i++) {
                vertex(reference, i, radius, 0);
                vertex(reference, i, radius, .22);
                vertex(reference, i + 1, radius, .22);
                vertex(reference, i, radius, .22);
                vertex(reference, i, radius, 1);
                vertex(reference, i + 1, radius, 1);
                vertex(reference, i, radius, .22);
                vertex(reference, i + 1, radius, 1);
                vertex(reference, i + 1, radius, .22);
            }
        }
        reference.finishDrawing();
        batch.finishDrawing();
        assertEquals(3 * 108, batch.getVertexCount());
        assertEquals(reference.getByteBuffer(), batch.getByteBuffer());
    }

    private static void vertex(BufferBuilder buffer, int i, double radius, double scale) {
        double a = i * Math.PI / 6;
        float alpha = scale == 0 ? .63F : scale == 1 ? 0 : .63F * .85F;
        buffer.pos(0D + Math.cos(a) * radius * scale, 0D + Math.sin(a) * radius * scale, -1.5)
                .color(.78F, .92F, 1F, alpha).endVertex();
    }
}
