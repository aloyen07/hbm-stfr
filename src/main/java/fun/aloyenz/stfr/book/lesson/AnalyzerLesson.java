package fun.aloyenz.stfr.book.lesson;

import java.util.Collections;

import fun.aloyenz.funbook.BookScreen;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.*;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.client.render.tile.RenderFuelSlot;
import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class AnalyzerLesson implements BookScreen.Lesson, StructureView.Scene {

    private static final BlockPos BASE = new BlockPos(14, -1, 14);
    private static final BlockPos SLOT = new BlockPos(14, 15, 20);
    private final StructureView view = new StructureView(StfrStructureTemplate.SIZE);
    private final ReadingState camera = new ReadingState();
    private final ItemStack capsule = new ItemStack(STFRItems.FUEL_CAPSULE);
    private final ItemStack analyzer = new ItemStack(STFRBlocks.STRUCTURE_ANALYZER);
    private final ItemStack wand = new ItemStack(STFRItems.REACTOR_ANALYSIS_WAND);
    private float reveal, focus, correction;
    private boolean highlight;
    private double radiusSquared;

    AnalyzerLesson() {
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells())
            view.put(cell.localPos, cell.expected);
        view.put(BASE, STFRBlocks.STRUCTURE_ANALYZER.getDefaultState());
    }

    public int stages() {
        return 4;
    }

    public ItemStack item(int index) {
        return index == 0 ? analyzer : wand;
    }

    public void draw(int step, float time) {
        reveal = step == 0 ? 0 : step == 1 ? ease(time / 36) : 1;
        focus = step < 2 ? 0 : step == 2 ? ease((time - 12) / 32) : 1;
        correction = step == 3 ? ease((time - 16) / 7) : 0;
        highlight = step >= 2 && correction < 1;
        radiusSquared = 900 * Math.pow(1 - focus, 4);
        camera.zoom = (float) (.93 * Math.pow(11, 1 - reveal) * Math.pow(11, focus));
        camera.pitch = -6 + 40 * (1 - reveal + focus);
        view.draw(camera, 23, 36, 192, 150, Collections.emptySet(), this);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public void transform() {
        GlStateManager.translate(0, 15 * (1 - reveal) - focus, -6 * focus);
    }

    public boolean visible(BlockPos pos) {
        if (pos.equals(BASE))
            return true;
        if (pos.equals(SLOT) || pos.getY() + 1 > reveal * 29)
            return false;
        return focus == 0 || pos.distanceSq(SLOT) <= radiusSquared;
    }

    public void details(BlockRendererDispatcher dispatcher) {
        if (reveal * 29 < 16)
            return;
        IBlockState slot = view.getBlockState(SLOT);
        GlStateManager.pushMatrix();
        GlStateManager.translate(14.5, 15.5, 20.5);
        GlStateManager.rotate(90 * (1 - correction), 1, 0, 0);
        GlStateManager.translate(-14.5, -15.5, -20.5);
        Tessellator tess = Tessellator.getInstance();
        tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
        dispatcher.getBlockModelRenderer().renderModelFlat(view, dispatcher.getModelForState(slot), slot, SLOT,
                tess.getBuffer(), false, 0L);
        tess.draw();
        RenderFuelSlot.renderCapsule(slot, capsule, 14, 15, 20, 0);
        GlStateManager.popMatrix();
        if (highlight) {
            GlStateManager.disableDepth();
            GlStateManager.disableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            AxisAlignedBB box = new AxisAlignedBB(SLOT).grow(.08 + .55 * (1 - focus));
            RenderGlobal.renderFilledBox(box, 1, .12f, .04f, .22f);
            RenderGlobal.drawSelectionBoundingBox(box, 1, .23f, .08f, 1);
            GlStateManager.enableTexture2D();
        }
    }
}
