package fun.aloyenz.stfr.client.render.core;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;

final class CoreGeometry {

    private CoreGeometry() {
    }

    static double progress(double tick, double from, double until) {
        return Math.max(0D, Math.min(1D, (tick - from) / (until - from)));
    }

    static double smooth(double value) {
        return value * value * (3D - 2D * value);
    }

    static void sphere(double radius, float red, float green, float blue, float alpha) {
        sphere(radius, red, green, blue, alpha, -1);
    }

    static void sphere(double radius, float red, float green, float blue, float opacity, double stripeTick) {
        boolean striped = stripeTick >= 0;
        final int rings = 16, sectors = 32;
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int ring = 0; ring < rings; ring++) {
            float alpha = opacity;
            if (striped) {
                if (stripeTick >= StfrCoreVaporizingState.SHIELD_END - 16 + ring)
                    continue;
                if (Math.sin(stripeTick * .47 + ring * 7.3) > .91)
                    alpha *= .18F;
            }
            double a0 = Math.PI * ring / rings;
            double a1 = Math.PI * (ring + (striped ? .44 : 1)) / rings;
            for (int sector = 0; sector < sectors; sector++) {
                double b0 = 2D * Math.PI * sector / sectors;
                double b1 = 2D * Math.PI * (sector + 1) / sectors;
                vertex(buffer, radius, a0, b0, red, green, blue, alpha);
                vertex(buffer, radius, a1, b0, red, green, blue, alpha);
                vertex(buffer, radius, a1, b1, red, green, blue, alpha);
                vertex(buffer, radius, a0, b0, red, green, blue, alpha);
                vertex(buffer, radius, a1, b1, red, green, blue, alpha);
                vertex(buffer, radius, a0, b1, red, green, blue, alpha);
            }
        }
        Tessellator.getInstance().draw();
    }

    private static void vertex(BufferBuilder buffer, double radius, double polar, double azimuth, float red,
            float green, float blue, float alpha) {
        double sin = Math.sin(polar);
        buffer.pos(radius * sin * Math.cos(azimuth), radius * Math.cos(polar), radius * sin * Math.sin(azimuth))
                .color(red, green, blue, alpha).endVertex();
    }
}
