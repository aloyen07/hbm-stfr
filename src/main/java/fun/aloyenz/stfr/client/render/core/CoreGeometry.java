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
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        appendSphere(buffer, radius, red, green, blue, opacity, stripeTick);
        Tessellator.getInstance().draw();
    }

    private static final int RINGS = 16, SECTORS = 32;
    private static final double[] X = new double[SECTORS + 1], Z = new double[SECTORS + 1];
    private static final Latitude[] EDGES = new Latitude[RINGS + 1], STRIPES = new Latitude[RINGS];
    // One render-thread scratch buffer, in POSITION_COLOR order.
    private static final int[] BAND = new int[SECTORS * 6 * 4];

    private record Latitude(double horizontal, double vertical) {

        Latitude(double ring) {
            this(Math.sin(Math.PI * ring / RINGS), Math.cos(Math.PI * ring / RINGS));
        }
    }

    static {
        for (int i = 0; i <= SECTORS; i++) {
            double azimuth = 2D * Math.PI * i / SECTORS;
            X[i] = Math.cos(azimuth);
            Z[i] = Math.sin(azimuth);
        }
        for (int row = 0; row <= RINGS; row++) {
            EDGES[row] = new Latitude(row);
            if (row < RINGS)
                STRIPES[row] = new Latitude(row + .44);
        }
    }

    static void appendSphere(BufferBuilder buffer, double radius, float red, float green, float blue, float opacity,
            double stripeTick) {
        boolean striped = stripeTick >= 0;
        int rgb = ((int) (red * 255F) & 255) | ((int) (green * 255F) & 255) << 8 | ((int) (blue * 255F) & 255) << 16;
        for (int ring = 0; ring < RINGS; ring++) {
            float alpha = opacity;
            if (striped) {
                if (stripeTick >= StfrCoreVaporizingState.SHIELD_END - RINGS + ring)
                    continue;
                if (Math.sin(stripeTick * .47 + ring * 7.3) > .91)
                    alpha *= .18F;
            }
            int color = rgb | (int) (alpha * 255F) << 24;
            Latitude a = EDGES[ring], b = striped ? STRIPES[ring] : EDGES[ring + 1];
            double ra = radius * a.horizontal, rb = radius * b.horizontal;
            double ya = radius * a.vertical, yb = radius * b.vertical;
            for (int sector = 0; sector < SECTORS; sector++) {
                int base = sector * 24;
                vertex(base, ra, ya, sector, color);
                vertex(base + 4, rb, yb, sector, color);
                vertex(base + 8, rb, yb, sector + 1, color);
                System.arraycopy(BAND, base, BAND, base + 12, 4);
                System.arraycopy(BAND, base + 8, BAND, base + 16, 4);
                vertex(base + 20, ra, ya, sector + 1, color);
            }
            buffer.addVertexData(BAND);
        }
    }

    private static void vertex(int index, double horizontal, double y, int sector, int color) {
        // Match BufferBuilder.pos adding its zero translation, including the sign of zero.
        BAND[index] = Float.floatToRawIntBits((float) (horizontal * X[sector] + 0D));
        BAND[index + 1] = Float.floatToRawIntBits((float) (y + 0D));
        BAND[index + 2] = Float.floatToRawIntBits((float) (horizontal * Z[sector] + 0D));
        BAND[index + 3] = color;
    }
}
