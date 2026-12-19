package fun.aloyenz.funbook;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import org.lwjgl.opengl.GL11;

/** Read-only neighbour access for baked models. No live world or ticking tiles. */
public final class StructureView implements IBlockAccess {

    private final Map<BlockPos, IBlockState> cells = new HashMap<>();
    public final int size;

    public StructureView(int size) {
        this.size = size;
    }

    public void clear() {
        cells.clear();
    }

    public void put(BlockPos pos, IBlockState state) {
        cells.put(pos, state);
    }

    public IBlockState getBlockState(BlockPos p) {
        return cells.getOrDefault(p, Blocks.AIR.getDefaultState());
    }

    public boolean isAirBlock(BlockPos p) {
        return !cells.containsKey(p);
    }

    public boolean isSideSolid(BlockPos p, EnumFacing side, boolean fallback) {
        return getBlockState(p).isSideSolid(this, p, side);
    }

    public TileEntity getTileEntity(BlockPos p) {
        return null;
    }

    public int getCombinedLight(BlockPos p, int light) {
        return 0xf000f0;
    }

    public Biome getBiome(BlockPos p) {
        return Biomes.PLAINS;
    }

    public int getStrongPower(BlockPos p, EnumFacing side) {
        return 0;
    }

    public WorldType getWorldType() {
        return WorldType.DEFAULT;
    }

    private boolean visible(ReadingState s, BlockPos pos) {
        int layer = pos.getY() + 1;
        return s.mode == 0 || (s.mode == 1 ? layer <= s.layer : layer == s.layer);
    }

    // Undo the same orthographic transforms used in draw(), front plane first.
    private Vec3d unproject(ReadingState s, double x, double y, double z) {
        double pitch = Math.toRadians(s.pitch), yaw = Math.toRadians(s.yaw);
        double v = y * Math.cos(pitch) + z * Math.sin(pitch);
        double w = z * Math.cos(pitch) - y * Math.sin(pitch);
        return new Vec3d(x * Math.cos(yaw) - w * Math.sin(yaw) + size * .5,
                v + (s.mode == 2 ? s.layer - .5 : size * .5), x * Math.sin(yaw) + w * Math.cos(yaw) + size * .5);
    }

    BlockPos pick(ReadingState s, double dx, double dy, int height) {
        double unit = (height - 10) * s.zoom / size;
        double x = (dx - s.dx) / unit, y = (s.dy - dy) / unit;
        Vec3d near = unproject(s, x, y, size * 2), far = unproject(s, x, y, -size * 2);
        double distance = Double.MAX_VALUE;
        BlockPos selected = null;
        for (BlockPos pos : cells.keySet()) {
            if (!visible(s, pos))
                continue;
            IBlockState state = getBlockState(pos).getActualState(this, pos);
            RayTraceResult hit = state.getBoundingBox(this, pos).offset(pos).calculateIntercept(near, far);
            if (hit != null && near.squareDistanceTo(hit.hitVec) < distance) {
                selected = pos;
                distance = near.squareDistanceTo(hit.hitVec);
            }
        }
        return selected;
    }

    public interface Scene {

        boolean visible(BlockPos pos);

        default IBlockState renderState(StructureView view, BlockPos pos, IBlockState state) {
            return state.getActualState(view, pos);
        }

        void transform();

        void details(BlockRendererDispatcher dispatcher);
    }

    public void draw(ReadingState s, int x, int y, int width, int height, Set<BlockPos> outline) {
        draw(s, x, y, width, height, outline, null);
    }

    public void draw(ReadingState s, int x, int y, int width, int height, Set<BlockPos> outline, Scene scene) {
        Minecraft mc = Minecraft.getMinecraft();
        BlockRendererDispatcher dispatcher = mc.getBlockRendererDispatcher();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.disableCull();
        GlStateManager.color(1, 1, 1, 1);
        try {
            // The caller clips both depth clear and geometry to the illustration.
            GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
            GlStateManager.translate(x + width / 2f + s.dx, y + height / 2f + s.dy, 100);
            float scale = (height - 10) * s.zoom / size;
            GlStateManager.scale(scale, -scale, scale);
            GlStateManager.rotate(s.pitch, 1, 0, 0);
            GlStateManager.rotate(s.yaw, 0, 1, 0);
            GlStateManager.translate(-size / 2f, s.mode == 2 ? .5f - s.layer : -size / 2f, -size / 2f);
            if (scene != null)
                scene.transform();
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder buffer = tess.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (Map.Entry<BlockPos, IBlockState> entry : cells.entrySet()) {
                BlockPos pos = entry.getKey();
                if (!visible(s, pos) || scene != null && !scene.visible(pos))
                    continue;
                IBlockState state = scene == null
                        ? entry.getValue().getActualState(this, pos)
                        : scene.renderState(this, pos, entry.getValue());
                dispatcher.getBlockModelRenderer().renderModelFlat(this, dispatcher.getModelForState(state), state, pos,
                        buffer, false, 0L);
            }
            tess.draw();
            if (scene != null)
                scene.details(dispatcher);
            if (!outline.isEmpty()) {
                GlStateManager.disableDepth();
                GlStateManager.disableTexture2D();
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                for (BlockPos pos : outline) {
                    if (!visible(s, pos))
                        continue;
                    boolean selected = s.selected != null && s.selected == pos.toLong();
                    RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(pos).grow(.02), 1f, selected ? .95f : .62f,
                            .12f, selected ? 1f : .6f);
                }
                GlStateManager.enableTexture2D();
            }
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.enableCull();
            GlStateManager.disableDepth();
            GlStateManager.color(1, 1, 1, 1);
        }
    }
}
