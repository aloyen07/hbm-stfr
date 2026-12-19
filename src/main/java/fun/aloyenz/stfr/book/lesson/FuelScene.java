package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import java.nio.DoubleBuffer;
import java.util.Collections;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.FluidDuctStandard;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.BlockLever;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.block.fluid.BlockCapsuleFiller;
import fun.aloyenz.stfr.block.fluid.BlockFuelSlot;
import fun.aloyenz.stfr.client.render.tile.RenderFuelSlot;
import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

/** The filler faces up. The slot above faces down into it. */
final class FuelScene implements StructureView.Scene {

    private final ReadingState camera = new ReadingState();
    private final StructureView model = new StructureView(1);
    private final BlockPos slot = BlockPos.ORIGIN.up();
    private final ItemStack capsule = new ItemStack(STFRItems.FUEL_CAPSULE);
    private final DoubleBuffer plane = BufferUtils.createDoubleBuffer(4);
    private int stage = -1;
    private float time;
    private boolean lubricant;
    private boolean swapping, empty, latched;
    private float travel;

    void lubrication(float t) {
        lubricant = true;
        try {
            draw(8, t);
        } finally {
            lubricant = false;
        }
    }

    void exchange(float slide, boolean vacant, boolean locked) {
        swapping = true;
        empty = vacant;
        latched = locked;
        travel = slide;
        try {
            draw(4, 0);
        } finally {
            swapping = false;
        }
    }

    FuelScene() {
        plane.put(new double[]{0, 0, -1, .5}).flip();
    }

    private void rebuild(int step) {
        model.clear();
        if (step == 4 || step == 8) {
            // Real local geometry at the west fuel slot and the east fluid port.
            BlockPos center = step == 4 ? new BlockPos(8, 14, 14) : new BlockPos(28, 14, 14);
            for (var cell : StfrStructureTemplate.cells()) {
                BlockPos p = cell.localPos.subtract(center);
                if (step == 4 && (p.getZ() < -1 || p.getZ() > 0 || p.equals(slot.up())))
                    continue;
                if (step == 8 && p.getX() < -3)
                    continue;
                if (Math.abs(p.getX()) <= 4 && Math.abs(p.getY()) <= 4 && Math.abs(p.getZ()) <= 3)
                    model.put(p, cell.expected);
            }
        } else {
            model.put(BlockPos.ORIGIN,
                    CAPSULE_FILLER.getDefaultState().withProperty(BlockCapsuleFiller.FACING, EnumFacing.UP));
            model.put(slot, FUEL_SLOT.getDefaultState().withProperty(BlockFuelSlot.FACING, EnumFacing.DOWN));
        }
        if (step != 4) {
            IBlockState pipe = ModBlocks.fluid_duct_neo.getDefaultState().withProperty(FluidDuctStandard.POS_X, true)
                    .withProperty(FluidDuctStandard.NEG_X, true);
            for (int n = 1; n <= 4; n++)
                model.put(new BlockPos(step == 8 ? n : -n, 0, 0), pipe);
        }
    }

    static boolean powered(float time) {
        return time >= 18 && time < 143;
    }

    static boolean locked(float time) {
        return time >= 18 && time < 158;
    }

    static int amount(float time) {
        return Math.max(0, Math.min(100, (int) time - 18)) * 1000;
    }

    void draw(int step, float t) {
        if (stage != step)
            rebuild(step);
        stage = step;
        time = t;
        if (step == 2 || step == 3) {
            model.put(BlockPos.ORIGIN.east(),
                    Blocks.LEVER.getDefaultState().withProperty(BlockLever.FACING, BlockLever.EnumOrientation.EAST)
                            .withProperty(BlockLever.POWERED, step == 3 && powered(time)));
        }
        camera.yaw = step == 8 ? -18 : step == 4 ? 0 : -24;
        camera.pitch = step == 8 ? 25 : step == 4 ? 0 : 17;
        camera.zoom = (step == 8 ? 15f : step == 4 ? 32f : 24f) / 140;
        model.draw(camera, 23, 36, 192, 150, Collections.emptySet(), this);
    }

    @Override
    public IBlockState renderState(StructureView view, BlockPos pos, IBlockState state) {
        // The preview has no pipe tiles, so retain the explicit east/west connections.
        if (state.getBlock() == ModBlocks.fluid_duct_neo)
            return state;
        return state.getActualState(view, pos);
    }

    public boolean visible(BlockPos pos) {
        return stage == 8 || !pos.equals(slot);
    }

    public void transform() {
        if (stage == 8)
            GlStateManager.translate(-3, -.7, 0);
        else
            GlStateManager.translate(stage == 4 ? 0 : 1, stage == 4 ? -1 : -.85, 0);
    }

    public void details(BlockRendererDispatcher renderer) {
        if (stage == 8) {
            CoolingScene.tank(6, 0, 1, true, lubricant ? 0xe3aa37 : FuelLesson.HELIUM);
        } else {
            IBlockState state = model.getBlockState(slot);
            GL11.glPushAttrib(GL11.GL_TRANSFORM_BIT);
            try {
                GL11.glClipPlane(GL11.GL_CLIP_PLANE0, plane);
                GL11.glEnable(GL11.GL_CLIP_PLANE0);
                Tessellator tess = Tessellator.getInstance();
                tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                renderer.getBlockModelRenderer().renderModelFlat(model, renderer.getModelForState(state), state, slot,
                        tess.getBuffer(), false, 0L);
                tess.draw();
            } finally {
                GL11.glPopAttrib();
            }
            if (swapping && empty)
                return;
            float slide = swapping ? travel : switch (stage) {
                case 2 -> 1 - PanelLesson.ease((time - 42) / 32);
                case 3 -> PanelLesson.ease((time - 173) / 25);
                default -> 1 - PanelLesson.ease((time - 10) / 32);
            };
            capsule.setItemDamage(
                    swapping ? (latched ? 1 : 0) : (stage == 3 && locked(time)) || (stage == 4 && time >= 60) ? 1 : 0);
            RenderFuelSlot.renderCapsule(state, capsule, 0, 1, 0, slide);
        }
        if (stage != 8 && !(stage == 3 && time >= 18 && time < 118))
            return;
        GlStateManager.disableTexture2D();
        for (double d = (time * .05) % 1.25; d < 5; d += 1.25)
            CoolingScene.cube(new Vec3d(lubricant ? 5.5 - d : .5 + d - (stage == 8 ? 0 : 5), .5, .5), .20,
                    lubricant ? 0xe3aa37 : stage == 8 ? FuelLesson.HELIUM : FuelLesson.DEUTERIUM);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
    }
}
