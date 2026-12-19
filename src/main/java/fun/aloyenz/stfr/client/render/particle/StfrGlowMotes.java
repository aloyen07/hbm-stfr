package fun.aloyenz.stfr.client.render.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

/** Camera-facing radial gradients; callers retain depth testing and do not write depth. */
public final class StfrGlowMotes {

    private static Vec3d right = new Vec3d(1, 0, 0), up = new Vec3d(0, 1, 0);
    private StfrGlowMotes() {
    }

    public static void prepare() {
        Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        if (camera == null)
            return;
        Vec3d look = camera.getLook(1);
        right = look.crossProduct(new Vec3d(0, 1, 0)).normalize();
        if (right.lengthSquared() < .01)
            right = new Vec3d(1, 0, 0);
        up = right.crossProduct(look).normalize();
    }

    // All callers use untranslated POSITION_COLOR triangle batches on the render thread.
    private static final int SIDES = 12;
    private static final double[] COS = new double[SIDES + 1], SIN = new double[SIDES + 1];
    private static final int[] POINTS = new int[(1 + 2 * (SIDES + 1)) * 4];
    private static final int[] TRIANGLES = new int[SIDES * 9 * 4];

    static {
        // Keep the original 2*pi endpoint as well as zero for identical floating-point output.
        for (int i = 0; i <= SIDES; i++) {
            COS[i] = Math.cos(i * Math.PI / 6);
            SIN[i] = Math.sin(i * Math.PI / 6);
        }
    }

    public static void append(BufferBuilder b, Vec3d center, double radius, float r, float g, float blue, float alpha) {
        append(b, center.x, center.y, center.z, radius, r, g, blue, alpha);
    }

    public static void append(BufferBuilder b, double cx, double cy, double cz, double radius, float r, float g,
            float blue, float alpha) {
        int rgb = channel(r) | channel(g) << 8 | channel(blue) << 16;
        int inner = rgb | channel(alpha * .85F) << 24;
        point(0, cx, cy, cz, 0, 0, rgb | channel(alpha) << 24);
        for (int i = 0; i <= SIDES; i++) {
            double x = COS[i] * radius, y = SIN[i] * radius;
            point(1 + i * 2, cx, cy, cz, x * .22, y * .22, inner);
            point(2 + i * 2, cx, cy, cz, x, y, rgb);
        }
        for (int i = 0; i < SIDES; i++) {
            int base = i * 9, a = 1 + 2 * i;
            copy(base, 0);
            copy(base + 1, a);
            copy(base + 2, a + 2);
            copy(base + 3, a);
            copy(base + 4, a + 1);
            copy(base + 5, a + 3);
            copy(base + 6, a);
            copy(base + 7, a + 3);
            copy(base + 8, a + 2);
        }
        b.addVertexData(TRIANGLES);
    }

    private static int channel(float value) {
        return (int) (value * 255F) & 255;
    }

    private static void point(int index, double cx, double cy, double cz, double x, double y, int rgba) {
        int offset = index * 4;
        POINTS[offset] = Float.floatToRawIntBits((float) (cx + right.x * x + up.x * y));
        POINTS[offset + 1] = Float.floatToRawIntBits((float) (cy + right.y * x + up.y * y));
        POINTS[offset + 2] = Float.floatToRawIntBits((float) (cz + right.z * x + up.z * y));
        POINTS[offset + 3] = rgba;
    }

    private static void copy(int vertex, int point) {
        System.arraycopy(POINTS, point * 4, TRIANGLES, vertex * 4, 4);
    }

    public static void vertex(BufferBuilder b, Vec3d p, float r, float g, float blue, float alpha) {
        b.pos(p.x, p.y, p.z).color(r, g, blue, alpha).endVertex();
    }
}
