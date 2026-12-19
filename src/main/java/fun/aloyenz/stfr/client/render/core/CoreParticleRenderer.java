package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.client.render.core.CoreGeometry.*;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.client.render.particle.StfrGlowMotes;
import fun.aloyenz.stfr.reactor.physics.StfrSelfDestructPalette;

final class CoreParticleRenderer {

    private CoreParticleRenderer() {
    }

    static void shieldParticles(double radius, double opacity, double time) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int echo = 2; echo >= 0; echo--) {
            double phase = time - echo * 1.5D;
            double y = Math.sin(phase * .038D) * radius * .82D;
            double ringRadius = Math.sqrt(Math.max(0D, radius * radius - y * y));
            for (int point = 0; point < 72; point++) {
                double angle = 2D * Math.PI * point / 72D + phase * .018D;
                double jitter = 1D + .012D * Math.sin(phase * .12D + point * 1.71D);
                float brightness = (float) (.85 + .15 * Math.sin(time * .09 + point * 1.71));
                mote(buffer, Math.cos(angle) * ringRadius * jitter, y, Math.sin(angle) * ringRadius * jitter,
                        echo == 0 ? .045D : .03D, .78F, .92F, 1F,
                        (float) (opacity * (echo == 0 ? .9 : .12 / echo)) * brightness);
            }
        }
        Tessellator.getInstance().draw();
    }

    /** Sparse red plasma motes orbit the active core. */
    static void coreParticles(double radius, double intensity, double time, StfrSelfDestructPalette.Color tint) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (int mote = 0; mote < 28; mote++) {
            double phase = time * .055D + mote * 2.399D;
            double latitude = Math.sin(phase * 1.37D) * .72D;
            double horizontal = Math.sqrt(1D - latitude * latitude) * radius * 1.04D;
            mote(buffer, Math.cos(phase) * horizontal, latitude * radius, Math.sin(phase) * horizontal, .045D, 1F,
                    tint == null ? .18F + .15F * (float) intensity : tint.green, tint == null ? .07F : tint.blue,
                    .25F + .65F * (float) intensity);
        }
        Tessellator.getInstance().draw();
    }

    static void mote(BufferBuilder buffer, double x, double y, double z, double radius, float red, float green,
            float blue, float alpha) {
        StfrGlowMotes.append(buffer, new Vec3d(x, y, z), radius, red, green, blue, alpha);
    }
}
