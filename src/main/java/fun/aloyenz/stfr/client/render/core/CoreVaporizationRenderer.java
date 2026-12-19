package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.client.render.core.CoreGeometry.*;

import java.util.List;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.client.render.particle.StfrGlowMotes;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;
import fun.aloyenz.stfr.structure.StfrElectrodes;

final class CoreVaporizationRenderer {

    private CoreVaporizationRenderer() {
    }

    static void vaporShockwave(double age) {
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        double wave = age / 18;
        sphere(1 + 28 * wave, 1F, .34F, .21F, (float) (.36 * (1 - wave)));
        if (age < 5)
            sphere(4, 1, 1, 1, (float) (1 - age / 5));
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
    }

    static double vaporShieldRadius(double formation, double tick) {
        double core = StfrCoreVaporizingState.coreRadius(tick);
        return core + (2.7 - core) * formation * (1 - StfrCoreVaporizingState.collapse(tick));
    }

    static void vaporBeams(double tick, double formation, double power, List<StfrElectrodes.Chain> electrodes) {
        float red = (float) smooth(progress(tick, 0, StfrCoreVaporizingState.BEAMS_RED));
        double radius = vaporShieldRadius(formation, tick);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        for (int layer = 0; layer < 2; layer++) {
            GlStateManager.glLineWidth(layer == 0 ? 7F : 2F);
            buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (StfrElectrodes.Chain chain : electrodes) {
                Vec3d start = chain.relativeTip();
                Vec3d contact = start.normalize().scale(radius);
                float alpha = (float) (power * (layer == 0 ? .21 : .85) * (chain.index < 0 ? 1 : .68));
                buffer.pos(start.x, start.y, start.z).color(.3F + .7F * red, .76F - .72F * red, 1F - .97F * red, alpha)
                        .endVertex();
                buffer.pos(contact.x, contact.y, contact.z).color(1F, 1F - .84F * red, 1F - .94F * red, alpha)
                        .endVertex();
            }
            Tessellator.getInstance().draw();
        }
        GlStateManager.glLineWidth(1F);
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (StfrElectrodes.Chain chain : electrodes) {
            Vec3d start = chain.relativeTip();
            Vec3d contact = start.normalize().scale(radius);
            double phase = (tick / 12 + chain.direction.ordinal() * .37 + (chain.index + 1) * .17) % 1;
            Vec3d pulse = start.add(contact.subtract(start).scale(phase));
            StfrGlowMotes.append(buffer, pulse, .055, 1F, 1F - .68F * red, 1F - .85F * red, (float) power);
            StfrGlowMotes.append(buffer, contact, .12, 1F, .09F, .04F, (float) (red * power * .52));
        }
        Tessellator.getInstance().draw();
    }

    static void implosionSparks(double tick, double collapse) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 128; i++) {
            double angle = i * 2.39996323;
            double y = (i + .5) / 64 - 1;
            double horizontal = Math.sqrt(1 - y * y);
            double x = Math.cos(angle) * horizontal, z = Math.sin(angle) * horizontal;
            double phase = (tick / 19 + i * .381966) % 1;
            double radius = (.15 + 8 * (1 - phase)) * (1 - collapse);
            double tail = radius + (.2 + phase) * (1 - collapse);
            float alpha = (float) (Math.sin(phase * Math.PI) * Math.min(1, collapse * 8));
            buffer.pos(x * radius, y * radius, z * radius).color(1F, .6F, .36F, alpha).endVertex();
            buffer.pos(x * tail, y * tail, z * tail).color(1F, 0F, 0F, 0F).endVertex();
        }
        Tessellator.getInstance().draw();
    }

    static void stripedShield(double formation, double tick) {
        double collapse = StfrCoreVaporizingState.collapse(tick);
        if (collapse >= 1)
            return;
        if (collapse > 0)
            implosionSparks(tick, collapse);
        double radius = vaporShieldRadius(formation, tick);
        double pulse = .81 + .19 * Math.sin(tick * (.31 + .003 * collapse));
        double fault = StfrCoreVaporizingState.disruption(tick);
        double fade = smooth(
                progress(tick, StfrCoreVaporizingState.SHIELD_END - 12, StfrCoreVaporizingState.SHIELD_END));
        float alpha = (float) (formation * pulse * (1 - .75 * fault) * (1 - fade));
        sphere(radius, .86F, .004F, .008F, .22F * alpha);
        sphere(radius + .006, 1F, .045F, .028F, .85F * alpha, tick);
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        sphere(radius * 1.04, 1F, .01F, .015F, .10F * alpha);
        if (fault > 0)
            sphere(radius * .84, 1F, .32F, .14F, (float) (fault * .46));
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
    }
}
