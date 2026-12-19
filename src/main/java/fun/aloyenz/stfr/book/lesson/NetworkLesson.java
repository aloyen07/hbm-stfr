package fun.aloyenz.stfr.book.lesson;

import java.util.*;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.energy.BlockCable;
import fun.aloyenz.funbook.BookScreen;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.block.logic.BlockLogicMainframe;
import fun.aloyenz.stfr.sound.STFRSounds;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class NetworkLesson implements BookScreen.Lesson, StructureView.Scene {

    private static final int IMPACT_TICK = 54;
    private static final BlockPos CENTER = StfrStructureTemplate.CENTER;
    private static final BlockPos FRAME = CENTER.west(26);
    private static final BlockPos JUNCTION = CENTER.west(16);
    private static final BlockPos FIRST_PORT = CENTER.west(14);
    private final ItemStack[] items = {new ItemStack(STFRBlocks.MAINFRAME), new ItemStack(STFRBlocks.DATA_CABLE),
            new ItemStack(STFRBlocks.RADIATION_SHIELDED_LOGIC_CABLE)};
    private final StructureView view = new StructureView(StfrStructureTemplate.SIZE);
    private final ReadingState camera = new ReadingState();
    private final List<List<BlockPos>> lines = new ArrayList<>();
    private final Map<BlockPos, Integer> cableOrder = new HashMap<>();
    private final List<BlockPos> broken = new ArrayList<>();
    private final List<BlockPos> walls = new ArrayList<>();
    private int stage, laid;
    private float time, overview, fall, room;

    NetworkLesson() {
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            view.put(cell.localPos, cell.expected);
            if (cell.localPos.getX() <= 6)
                broken.add(cell.localPos);
        }
        IBlockState frame = STFRBlocks.MAINFRAME.getDefaultState().withProperty(BlockLogicMainframe.FACING,
                EnumFacing.SOUTH);
        view.put(FRAME, frame);
        view.put(FRAME.up(), frame);
        for (int depth = 1; depth <= 30; depth++)
            view.put(FRAME.down(depth), ModBlocks.red_cable.getDefaultState());
        line(FRAME, FIRST_PORT);
        for (EnumFacing side : new EnumFacing[]{EnumFacing.UP, EnumFacing.DOWN, EnumFacing.NORTH, EnumFacing.SOUTH}) {
            line(JUNCTION, JUNCTION.offset(side, 16), CENTER.offset(side, 16), CENTER.offset(side, 14));
        }
        line(CENTER.north(16), CENTER.north(16).east(16), CENTER.east(16), CENTER.east(14));
        for (BlockPos pos : BlockPos.getAllInBox(FRAME.add(-2, -1, -2), FRAME.add(2, 3, 2))) {
            if (pos.equals(FRAME.down()) || cableOrder.containsKey(pos))
                continue;
            if (Math.abs(pos.getX() - FRAME.getX()) == 2 || Math.abs(pos.getZ() - FRAME.getZ()) == 2
                    || Math.abs(pos.getY() - FRAME.getY() - 1) == 2)
                walls.add(pos);
        }
    }

    // Each run ends at a reactor port. Keep the endpoints intact.
    private void line(BlockPos start, BlockPos... corners) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos pos = start;
        path.add(pos);
        for (BlockPos end : corners) {
            while (!pos.equals(end)) {
                pos = pos.add(Integer.signum(end.getX() - pos.getX()), Integer.signum(end.getY() - pos.getY()),
                        Integer.signum(end.getZ() - pos.getZ()));
                path.add(pos);
            }
        }
        for (int i = 1; i < path.size() - 1; i++) {
            cableOrder.put(path.get(i), cableOrder.size());
            view.put(path.get(i), STFRBlocks.DATA_CABLE.getDefaultState());
        }
        lines.add(path);
    }

    public ItemStack item(int index) {
        return items[index];
    }

    public int stages() {
        return 7;
    }

    private float ease(float start, float duration) {
        float t = MathHelper.clamp((time - start) / duration, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static boolean failure(int step) {
        return step == 3 || step == 5;
    }

    public void tick(int step, int elapsed) {
        if (failure(step) && elapsed == IMPACT_TICK) {
            Minecraft.getMinecraft().getSoundHandler()
                    .playSound(PositionedSoundRecord.getRecord(STFRSounds.STABILIZER_IMPACT, 1f, .35f));
        }
    }

    public void draw(int step, float ticks) {
        stage = step;
        time = ticks;
        overview = step < 2 ? 0 : step == 2 ? ease(0, 38) : 1;
        room = step == 6 ? ease(0, 36) : 0;
        fall = failure(step) ? MathHelper.clamp((time - 20) / (IMPACT_TICK - 20), 0, 1) : 0;
        float shake = failure(step) && time >= IMPACT_TICK ? 1 - ease(IMPACT_TICK, 10) : 0;
        camera.dx = 1.6f * shake * (float) Math.sin((time - IMPACT_TICK) * 2.3);
        camera.dy = 2 * shake * (float) Math.cos((time - IMPACT_TICK) * 1.7);
        int trunk = lines.get(0).size() - 2;
        laid = step < 2
                ? 0
                : step == 2
                        ? Math.round(trunk * ease(28, 40))
                        : step == 3
                                ? trunk
                                : step == 4
                                        ? trunk + Math.round((cableOrder.size() - trunk) * ease(0, 80))
                                        : cableOrder.size();
        float close = step == 0 ? 53 + 15 * ease(0, 20) : step == 1 ? 68 - 39 * ease(0, 20) : 29;
        float unit = (float) (close * Math.pow(3.62 / close, overview) * Math.pow(4.4, room));
        camera.zoom = unit * view.size / 140;
        camera.pitch = 20 + 5 * room;
        camera.yaw = 27;
        view.put(FRAME.east(2),
                (room > 0 ? STFRBlocks.RADIATION_SHIELDED_LOGIC_CABLE : STFRBlocks.DATA_CABLE).getDefaultState());
        view.draw(camera, 23, 36, 192, 150, Collections.emptySet(), this);
    }

    public void transform() {
        GlStateManager.translate(26 - 21 * overview * (1 - room), -room, 0);
    }

    public boolean visible(BlockPos pos) {
        if (pos.equals(FRAME))
            return true;
        if (pos.equals(FRAME.up()))
            return stage > 1 || stage == 1 && time >= 12;
        if (pos.getX() == FRAME.getX() && pos.getY() < FRAME.getY())
            return stage > 1 || stage == 1 && time >= 20;
        Integer order = cableOrder.get(pos);
        if (order != null)
            return order < laid && (room < 1 || order < 9);
        return overview > 0 && room < 1 && (fall == 0 || pos.getX() > 6);
    }

    private boolean connected(BlockPos pos) {
        if (pos.equals(FRAME))
            return true;
        if (cableOrder.containsKey(pos))
            return visible(pos);
        return view.getBlockState(pos).getBlock() == STFRBlocks.MULTI_FLUID_PORT && visible(pos);
    }

    // The book has no ticking tiles. Resolve connections against the visible network.
    public IBlockState renderState(StructureView scene, BlockPos pos, IBlockState state) {
        if (state.getBlock() == ModBlocks.red_cable)
            return state.withProperty(BlockCable.POS_Y, true).withProperty(BlockCable.NEG_Y, true);
        if (state.getBlock() == STFRBlocks.DATA_CABLE)
            return state.withProperty(BlockCable.POS_X, connected(pos.east()))
                    .withProperty(BlockCable.NEG_X, connected(pos.west()))
                    .withProperty(BlockCable.POS_Y, connected(pos.up()))
                    .withProperty(BlockCable.NEG_Y, connected(pos.down()))
                    .withProperty(BlockCable.POS_Z, connected(pos.south()))
                    .withProperty(BlockCable.NEG_Z, connected(pos.north()));
        return state.getActualState(scene, pos);
    }

    private void block(BlockRendererDispatcher renderer, BlockPos pos, IBlockState state) {
        renderer.getBlockModelRenderer().renderModelFlat(view, renderer.getModelForState(state), state, pos,
                Tessellator.getInstance().getBuffer(), false, 0L);
    }

    public void details(BlockRendererDispatcher renderer) {
        Tessellator tess = Tessellator.getInstance();
        if (fall > 0 && fall < 1) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(7 - 2 * fall, 14.5 - 23 * fall * fall, 14.5);
            GlStateManager.rotate(55 * fall, 0, 0, 1);
            GlStateManager.translate(-7, -14.5, -14.5);
            tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (BlockPos pos : broken)
                block(renderer, pos, view.getBlockState(pos));
            tess.draw();
            GlStateManager.popMatrix();
        }
        if (fall > 0) {
            tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (int z = 12; z <= 16; z++) {
                BlockPos flame = new BlockPos(7, 18, z);
                while (flame.getY() > 14 && view.getBlockState(flame.down()).getBlock() == Blocks.AIR)
                    flame = flame.down();
                block(renderer, flame, Blocks.FIRE.getDefaultState().getActualState(view, flame));
            }
            tess.draw();
        }
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (room > 0) {
            tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (BlockPos pos : walls) {
                if (pos.getY() - 13 >= 5 * ease(36, 38))
                    continue;
                // Peel back the near corner after showing the sealed room.
                BlockPos local = pos.subtract(FRAME);
                int distance = local.getX() - local.getZ();
                if (local.getY() > -1 && distance < -4 + 6 * ease(77, 17))
                    continue;
                boolean slab = local.getY() == -1 || local.getY() == 3;
                block(renderer, pos, (slab ? ModBlocks.brick_concrete : ModBlocks.reinforced_glass).getDefaultState());
            }
            tess.draw();
        }
        GlStateManager.disableTexture2D();
        GlStateManager.disableDepth();
        if (stage == 1 && time >= 20) {
            for (int sign : new int[]{-1, 1}) {
                double y = 15 + sign * ((time - 20) % 30 / 13 - .95);
                double x = FRAME.getX() + .5 + sign * .34;
                for (int i = 0; i < 4; i++) {
                    double w = .04 + i * .035;
                    double tip = y - sign * i * .08;
                    RenderGlobal.renderFilledBox(new AxisAlignedBB(x - w, tip, 15, x + w, tip + .08, 15.05), 1, .8f,
                            .15f, 1);
                }
            }
        }
        if (room == 1) {
            RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(FRAME.east(2)).grow(.04), 1, .78f, .25f, 1);
        } else if (stage >= 2)
            signals();
        GlStateManager.enableTexture2D();
    }

    private void signals() {
        for (int i = 0; i < lines.size(); i++) {
            List<BlockPos> path = lines.get(i);
            if (i > 0 && !visible(path.get(1)))
                continue;
            BlockPos port = path.get(path.size() - 1);
            boolean lost = i == 0 && fall > 0;
            if (!lost && visible(path.get(path.size() - 2))) {
                AxisAlignedBB box = new AxisAlignedBB(port).grow(.4);
                RenderGlobal.drawSelectionBoundingBox(box, 0, .9f, 1, 1);
            }
            if (lost && stage == 3)
                continue;
            int end = lost ? path.indexOf(JUNCTION) : path.size() - 1;
            for (float d = time * .24f % 7; d < end; d += 7) {
                int index = (int) d;
                BlockPos next = path.get(index + 1);
                if (index + 1 < end && !visible(next))
                    break;
                Vec3d point = new Vec3d(path.get(index)).add(.5, .5, .5);
                Vec3d delta = new Vec3d(next.subtract(path.get(index)));
                point = point.add(delta.scale(d - index));
                AxisAlignedBB pulse = new AxisAlignedBB(point.x, point.y, point.z, point.x, point.y, point.z).grow(.35);
                RenderGlobal.renderFilledBox(pulse, .08f, .85f, 1, .85f);
            }
        }
    }
}
