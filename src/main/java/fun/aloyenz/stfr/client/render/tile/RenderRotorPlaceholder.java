package fun.aloyenz.stfr.client.render.tile;

import java.util.List;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.client.render.StfrClientVisuals;
import fun.aloyenz.stfr.reactor.physics.StfrRotorRunout;
import fun.aloyenz.stfr.tile.reactor.TileEntityRotorPlaceholder;

/** Each invisible rotor anchor draws its own saved source block. */
public final class RenderRotorPlaceholder extends TileEntitySpecialRenderer<TileEntityRotorPlaceholder> {

    @Override
    public void render(TileEntityRotorPlaceholder tile, double x, double y, double z, float partialTicks,
            int destroyStage, float alpha) {
        IBlockState state = tile.original();
        if (state == null || tile.getWorld() == null)
            return;
        Minecraft mc = Minecraft.getMinecraft();
        IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(state);
        float oldX = OpenGlHelper.lastBrightnessX, oldY = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.enableLighting();
            GlStateManager.color(1F, 1F, 1F, 1F);
            transform(tile, x, y, z, partialTicks);
            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
            for (EnumFacing face : EnumFacing.VALUES)
                append(buffer, model.getQuads(state, face, 0L));
            append(buffer, model.getQuads(state, null, 0L));
            tessellator.draw();
        } finally {
            GlStateManager.popMatrix();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldX, oldY);
        }
    }

    /** Same white tint and face normals as renderModelBrightnessColor, in one draw per anchor. */
    static void append(BufferBuilder buffer, List<BakedQuad> quads) {
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            buffer.addVertexData(quad.getVertexData());
            buffer.putColorRGB_F4(1F, 1F, 1F);
            EnumFacing face = quad.getFace();
            buffer.putNormal(face.getXOffset(), face.getYOffset(), face.getZOffset());
        }
    }

    private static void transform(TileEntityRotorPlaceholder tile, double x, double y, double z, float partialTicks) {
        BlockPos pos = tile.getPos(), pivot = tile.pivot();
        GlStateManager.translate(x + pivot.getX() - pos.getX() + .5D, y + pivot.getY() - pos.getY() + .5D,
                z + pivot.getZ() - pos.getZ() + .5D);
        EnumFacing axis = tile.axis();
        BlockPos offset = pivot.subtract(tile.center());
        EnumFacing side = offset.equals(BlockPos.ORIGIN)
                ? axis
                : EnumFacing.getFacingFromVector(offset.getX(), offset.getY(), offset.getZ());
        StfrRotorRunout.Sample runout = StfrClientVisuals.rotorRunout(tile.getWorld(), tile.center(), partialTicks,
                axis);
        if (runout.tilt != 0 || runout.nutation != 0 || runout.axial != 0) {
            // Both tilt axes are transverse to this stabilizer, including the vertical pair.
            int tx = axis.getAxis() == EnumFacing.Axis.X ? 0 : 1;
            int ty = axis.getAxis() == EnumFacing.Axis.X ? 1 : 0;
            GlStateManager.rotate((float) runout.tilt, tx, ty, 0);
            GlStateManager.rotate((float) runout.nutation, -axis.getZOffset() * ty, axis.getZOffset() * tx,
                    axis.getXOffset() * ty - axis.getYOffset() * tx);
            GlStateManager.translate(axis.getXOffset() * runout.axial, axis.getYOffset() * runout.axial,
                    axis.getZOffset() * runout.axial);
        }
        GlStateManager.rotate(
                (float) Math
                        .toDegrees(-StfrClientVisuals.rotorAngle(tile.getWorld(), tile.center(), partialTicks, side)),
                tile.axis().getXOffset(), tile.axis().getYOffset(), tile.axis().getZOffset());
        GlStateManager.translate(pos.getX() - pivot.getX() - .5D, pos.getY() - pivot.getY() - .5D,
                pos.getZ() - pivot.getZ() - .5D);
    }
}
