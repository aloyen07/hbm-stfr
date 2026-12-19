package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.client.render.core.CoreGeometry.*;

import java.util.List;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.structure.StfrElectrodes;

final class CoreBeamRenderer {

    private CoreBeamRenderer() {
    }

    static void beams(double progress, double time, boolean bright, List<StfrElectrodes.Chain> electrodes) {
        GlStateManager.glLineWidth(bright ? 3.5F : 7.0F);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (StfrElectrodes.Chain chain : electrodes) {
            if (chain.index < 0)
                continue;
            EnumFacing direction = chain.direction;
            int spoke = chain.index;
            Vec3d tip = chain.relativeTip();
            double sx = tip.x, sy = tip.y, sz = tip.z;
            // The beam reaches the center as it forms; a brighter band travels inward.
            double reach = progress;
            double phase = (time * .032D + direction.ordinal() * .13D + spoke * .19D) % 1D;
            double bandStart = Math.max(0D, Math.min(reach, phase * reach));
            double bandEnd = Math.min(reach, bandStart + .28D * reach);
            float pulse = (float) (Math.sin(Math.PI * phase) * progress);
            float a = (float) progress * (bright ? .28F : .16F);
            buffer.pos(sx, sy, sz).color(bright ? .78F : .18F, bright ? .95F : .60F, 1F, a).endVertex();
            buffer.pos(sx * (1D - reach), sy * (1D - reach), sz * (1D - reach)).color(1F, 1F, 1F, a).endVertex();
            float bandAlpha = pulse * (bright ? .85F : .30F);
            buffer.pos(sx * (1D - bandStart), sy * (1D - bandStart), sz * (1D - bandStart))
                    .color(bright ? .78F : .18F, bright ? .95F : .60F, 1F, bandAlpha).endVertex();
            buffer.pos(sx * (1D - bandEnd), sy * (1D - bandEnd), sz * (1D - bandEnd)).color(1F, 1F, 1F, bandAlpha)
                    .endVertex();
        }
        Tessellator.getInstance().draw();
        GlStateManager.glLineWidth(1F);
    }

    /** Six central CRITICAL electrode tips carry a denser, pulsing ignition current. */
    static void primaryBeams(double progress, double time, List<StfrElectrodes.Chain> electrodes) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        for (int layer = 0; layer < 3; layer++) {
            GlStateManager.glLineWidth(layer == 0 ? 12F : layer == 1 ? 7F : 3F);
            buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (StfrElectrodes.Chain chain : electrodes) {
                if (chain.index >= 0)
                    continue;
                EnumFacing direction = chain.direction;
                Vec3d tip = chain.relativeTip();
                double pulse = .78D + .22D * Math.sin(time * .25D + direction.ordinal());
                float alpha = (float) (progress * pulse * (layer == 0 ? .18D : layer == 1 ? .38D : .88D));
                double endpoint = 1D - progress;
                buffer.pos(tip.x, tip.y, tip.z).color(layer == 0 ? .12F : .72F, layer == 0 ? .58F : .96F, 1F, alpha)
                        .endVertex();
                buffer.pos(tip.x * endpoint, tip.y * endpoint, tip.z * endpoint).color(1F, 1F, 1F, alpha).endVertex();
            }
            Tessellator.getInstance().draw();
        }
        GlStateManager.glLineWidth(1F);
    }

    static void primaryBeamSparks(double progress, double time, List<StfrElectrodes.Chain> electrodes) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (StfrElectrodes.Chain chain : electrodes) {
            if (chain.index >= 0)
                continue;
            EnumFacing direction = chain.direction;
            Vec3d tip = chain.relativeTip();
            for (int spark = 0; spark < 28; spark++) {
                double phase = (time * .075D + spark * .6180339887D + direction.ordinal() * .17D) % 1D;
                double along = 1D - phase * progress;
                double twist = time * .31D + spark * 2.4D;
                double radius = .11D + .11D * Math.sin(time * .42D + spark * 1.7D);
                double ox = direction.getAxis() == EnumFacing.Axis.X ? 0D : Math.cos(twist) * radius;
                double oy = direction.getAxis() == EnumFacing.Axis.Y ? 0D : Math.sin(twist) * radius;
                double oz = direction.getAxis() == EnumFacing.Axis.Z ? 0D : Math.cos(twist + 1.57D) * radius;
                CoreParticleRenderer.mote(buffer, tip.x * along + ox, tip.y * along + oy, tip.z * along + oz,
                        .027D + .018D * Math.sin(time * .21D + spark), .78F, .96F, 1F,
                        (float) (progress * (.35D + .65D * Math.sin(Math.PI * phase))));
            }
        }
        Tessellator.getInstance().draw();
    }

    /** Small energy motes travel from each electrode to the forming core. */
    static void beamParticles(double progress, double time, List<StfrElectrodes.Chain> electrodes) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        for (StfrElectrodes.Chain chain : electrodes) {
            if (chain.index < 0)
                continue;
            EnumFacing direction = chain.direction;
            int spoke = chain.index;
            Vec3d tip = chain.relativeTip();
            double sx = tip.x, sy = tip.y, sz = tip.z;
            for (int mote = 0; mote < 3; mote++) {
                double phase = (time * .046D + direction.ordinal() * .17D + spoke * .23D + mote / 3D) % 1D;
                double along = phase * progress;
                CoreParticleRenderer.mote(buffer, sx * (1D - along), sy * (1D - along), sz * (1D - along), .035D, .76F,
                        .96F, 1F, (float) (progress * Math.sin(Math.PI * phase)));
            }
        }
        Tessellator.getInstance().draw();
    }

    /** A horizontal circle of particles sweeps repeatedly over the shield's surface. */
}
