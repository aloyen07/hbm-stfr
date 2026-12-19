package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.book.lesson.ReactorLesson.Step.*;

import java.nio.DoubleBuffer;
import java.util.*;

import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.block.reactor.BlockTechnetiumElectrode;
import fun.aloyenz.stfr.book.lesson.ReactorLesson.Step;
import fun.aloyenz.stfr.client.render.core.RenderReactorCore;
import fun.aloyenz.stfr.client.render.tile.RenderElectrodeProxy;
import fun.aloyenz.stfr.client.render.tile.RenderFuelSlot;
import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.reactor.simulation.BookSimulation;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrElectrodes;
import fun.aloyenz.stfr.structure.StfrRotorTemplate;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

public final class ReactorIllustration implements StructureView.Scene {

    private static final int C = 14;
    private final StructureView model = new StructureView(29);
    private final ReadingState camera = new ReadingState();
    private final List<StfrStructureTemplate.Cell> hatches = new ArrayList<>();
    private final Set<BlockPos> locking = new HashSet<>();
    private final Set<Long> rotating = new HashSet<>();
    private final Map<EnumFacing, List<BlockPos>> rotors = new EnumMap<>(EnumFacing.class);
    private final List<BlockPos> slots = new ArrayList<>();
    private final ItemStack capsule = new ItemStack(STFRItems.FUEL_CAPSULE, 1, 1);
    private final List<StfrElectrodes.Chain> electrodes = new ArrayList<>();
    private final Set<BlockPos> mounts = new HashSet<>();
    private final DoubleBuffer slotPlane = BufferUtils.createDoubleBuffer(4);
    private BlockPos leftSlot;
    private Step step;
    private float time, zoom, focus, startup;
    private int back, front;

    public ReactorIllustration() {
        slotPlane.put(new double[]{0, 0, -1, C + .5}).flip();
        Map<Long, EnumFacing> axes = new HashMap<>();
        StfrRotorTemplate.populate(rotating, axes, new HashMap<>());
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            BlockPos pos = cell.localPos;
            model.put(pos, cell.expected);
            switch (cell.defaultRole) {
                case HATCH, HATCH_FREE -> hatches.add(cell);
            }
            // The six outer sets of lightning rods retain their authored facing.
            if (cell.expected.getBlock() instanceof BlockTechnetiumElectrode
                    && (cell.defaultRole == StfrBlockRole.ELECTRODE || cell.defaultRole == StfrBlockRole.CRITICAL))
                mounts.add(pos);
            if (cell.expected.getBlock() == STFRBlocks.FUEL_SLOT) {
                slots.add(pos);
                if (pos.getZ() == C && pos.getX() < C)
                    leftSlot = pos;
            }
            if (rotating.contains(pos.toLong())) {
                long pivot = Collections.min(axes.keySet(),
                        Comparator.comparingDouble(key -> pos.distanceSq(BlockPos.fromLong(key))));
                rotors.computeIfAbsent(axes.get(pivot), key -> new ArrayList<>()).add(pos);
            }
        }
        for (StfrElectrodes.Chain chain : StfrElectrodes.chains())
            if (chain.direction.getAxis() != EnumFacing.Axis.Z)
                electrodes.add(chain);
    }

    private BookSimulation sim;
    public void simulate(BookSimulation state, float yaw, float pitch, float scale, int cut) {
        sim = state;
        step = START;
        time = state.ticks % 36000;
        startup = switch (state.phase) {
            case OFFLINE, LOCKING, BREAKERS -> 0;
            case STARTUP -> state.age;
            default -> 900;
        };
        shutdownTick = state.phase == BookSimulation.Phase.STOPPING ? state.age : -1;
        back = cut == 2 ? 13 : 0;
        front = cut == 0 ? 28 : cut == 1 ? 14 : 15;
        camera.yaw = yaw;
        camera.pitch = pitch;
        int height = state.alerts.isEmpty() ? 135 : 111;
        camera.zoom = scale * 29 / 125;
        model.draw(camera, 23, 38, 192, height, Collections.emptySet(), this);
    }

    private int side(BlockPos pos) {
        return EnumFacing.getFacingFromVector(pos.getX() - 14, pos.getY() - 14, pos.getZ() - 14).getIndex();
    }

    static final int PERIOD = 240;

    static float change(float time) {
        float tick = time % PERIOD;
        return PanelLesson.ease(Math.min(tick, 220 - tick) / 100);
    }

    // Integral of smoothstep, so changing speed never jumps or reverses the phase.
    static double accumulatedChange(float time) {
        double tick = time % PERIOD;
        double t = Math.min(tick, 220 - tick) / 100;
        double ramp = t <= 0 ? 0 : t >= 1 ? 50 : 100 * t * t * t * (1 - .5 * t);
        return (time - time % PERIOD) / 2 + (tick <= 100 ? ramp : tick < 120 ? tick - 50 : 120 - ramp);
    }

    int layers() {
        return front - back + 1;
    }

    private static final BlockPos SERVICE_BLOCK = new BlockPos(25, 14, 15);
    private float serviceFocus;
    private boolean missing;

    void service(float time, float close, boolean highlight, boolean missingBlock) {
        serviceFocus = close;
        missing = missingBlock;
        if (highlight)
            locking.add(SERVICE_BLOCK);
        try {
            shutdown(0, time, EnumFacing.EAST);
        } finally {
            serviceFocus = 0;
            missing = false;
        }
    }

    private float shutdownTick = -1;

    void shutdown(float tick, float time, EnumFacing inspect) {
        shutdownTick = tick;
        try {
            if (inspect != null && serviceFocus == 0)
                locking.addAll(rotors.getOrDefault(inspect, Collections.emptyList()));
            draw(inspect == null ? START : CUT, time);
        } finally {
            shutdownTick = -1;
            locking.clear();
        }
    }

    void drawLocking(int tick) {
        try {
            for (var cell : hatches) {
                int delay = cell.localPos.getY();
                if (tick < delay)
                    continue;
                IBlockState state = cell.expected;
                var open = state.getBlock().getBlockState().getProperty("open");
                if (open == null)
                    continue;
                model.put(cell.localPos, state.cycleProperty(open));
                if (tick - delay < 10)
                    locking.add(cell.localPos);
            }
            draw(CUT, 0);
        } finally {
            for (var cell : hatches)
                model.put(cell.localPos, cell.expected);
            locking.clear();
        }
    }

    void draw(Step step, float time) {
        this.step = step;
        this.time = time;
        float transition = PanelLesson.ease(time / 68);
        float cut = step == CUT ? (shutdownTick >= 0 ? 0 : transition) : 1;
        back = Math.round(13 * cut);
        front = 28 - back;
        if (step != CUT && step != START && (step != FEED || time >= 15))
            front = 14;
        startup = step == START ? Math.min(900, 310 + time * 4.91f) : 900;
        camera.yaw = 32 * (1 - cut);
        camera.pitch = 22 * (1 - cut);
        zoom = switch (step) {
            case CUT -> 3.45f + 1.25f * cut;
            case START -> 4.7f + 3.6f * transition;
            case FEED -> 8.3f + 3.3f * transition;
            case REGIONS -> 11.6f + 6 * transition;
            case ROTOR -> 5 + 13 * transition;
            case STABILIZER -> 5.8f;
            case INPUT -> 11.6f;
            case TRANSFER, PRODUCTS, PERMEATE, VENT, GAS, HEAT, BALANCE -> 16;
            default -> 34;
        };
        focus = step == ROTOR ? 10 * transition : 0;
        if (step == ROTOR) {
            camera.yaw = -36 * transition;
            camera.pitch = 18 * transition;
        }
        if (shutdownTick >= 0 && step == START)
            zoom = 7;
        if (serviceFocus > 0) {
            camera.pitch = 22 - 10 * serviceFocus;
            camera.yaw = 32 - 49 * serviceFocus;
            zoom = 3.45f + 21 * serviceFocus;
        }
        camera.zoom = zoom * 29 / 140;
        model.draw(camera, 23, 36, 192, 150, locking, this);
        if (shutdownTick < 0 && step != CUT && step != ROTOR)
            diagram();
    }

    int capsuleX() {
        return Math.round(119 + (leftSlot.getX() - C) * zoom);
    }

    int capsuleTop() {
        return Math.round(111 + capsuleY(leftSlot) - ringRadius());
    }

    // Locked capsule spans local Z 0..26 pixels, with its valve pointing down.
    private float capsuleY(BlockPos slot) {
        return (C - slot.getY() + 5f / 16) * zoom;
    }

    private float ringRadius() {
        return zoom * (.94f + .05f * (float) Math.sin(time / 8));
    }

    int shieldX() {
        return Math.round(119 + 1.2f * zoom);
    }

    int caseX() {
        return Math.round(119 + 3.5f * zoom);
    }

    static int shieldLoad(double progress) {
        return (int) Math.floor(80 + 40 * progress);
    }

    static double shieldStrength(float time) {
        // The load reaches 100% at tick 50 and falls below it after tick 170.
        float tick = time % PERIOD;
        if (tick <= 50)
            return 100;
        if (tick <= 170)
            return 100 - 20 * PanelLesson.ease((tick - 50) / 120);
        return 80 + 20 * PanelLesson.ease((tick - 170) / 70);
    }

    static double relativePower(double progress) {
        return 100 - 36 * Math.pow(2 * progress - 1, 2);
    }

    public void transform() {
        GlStateManager.translate(-focus - 11 * serviceFocus, 0, -serviceFocus);
    }

    private boolean sliced(BlockPos pos) {
        if (sim != null && pos.distanceSq(14, 14, 14) > 64 && sim.broken[side(pos)])
            return false;
        return pos.getZ() >= back && pos.getZ() <= front;
    }

    private boolean sectionSlots() {
        return front == C && (step == FEED || step == INPUT);
    }

    public boolean visible(BlockPos pos) {
        if (missing && SERVICE_BLOCK.equals(pos))
            return false;
        if (step != CUT && (mounts.contains(pos) || (sectionSlots() && slots.contains(pos))))
            return false;
        return sliced(pos) && !rotating.contains(pos.toLong());
    }

    public void details(BlockRendererDispatcher renderer) {
        GlStateManager.pushMatrix();
        if (sectionSlots()) {
            // Cut only the front half of the receptacle, leaving its walls around the capsule.
            GL11.glPushAttrib(GL11.GL_TRANSFORM_BIT);
            try {
                GL11.glClipPlane(GL11.GL_CLIP_PLANE0, slotPlane);
                GL11.glEnable(GL11.GL_CLIP_PLANE0);
                Tessellator tess = Tessellator.getInstance();
                tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                for (BlockPos pos : slots)
                    if (sliced(pos)) {
                        IBlockState state = model.getBlockState(pos);
                        renderer.getBlockModelRenderer().renderModelFlat(model, renderer.getModelForState(state), state,
                                pos, tess.getBuffer(), false, 0L);
                    }
                tess.draw();
            } finally {
                GL11.glPopAttrib();
            }
        }
        GlStateManager.translate(14.5, 14.5, 14.5);
        for (Map.Entry<EnumFacing, List<BlockPos>> group : rotors.entrySet()) {
            EnumFacing axis = group.getKey();
            GlStateManager.pushMatrix();
            float angle = step == CUT ? 0 : time * 2.8f;
            if (shutdownTick >= 0)
                angle = shutdownTick >= 465 ? 0 : time * 2.8f;
            else if (step == START)
                angle *= PanelLesson.ease(time / 35);
            if (sim != null)
                angle = sim.broken[axis.getIndex()] ? 0 : sim.rotorDegrees();
            GlStateManager.rotate(angle, axis.getXOffset(), axis.getYOffset(), axis.getZOffset());
            GlStateManager.translate(-14.5, -14.5, -14.5);
            Tessellator tess = Tessellator.getInstance();
            tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            for (BlockPos pos : group.getValue()) {
                if (!sliced(pos))
                    continue;
                IBlockState state = model.getBlockState(pos).getActualState(model, pos);
                renderer.getBlockModelRenderer().renderModelFlat(model, renderer.getModelForState(state), state, pos,
                        tess.getBuffer(), false, 0L);
            }
            tess.draw();
            GlStateManager.popMatrix();
        }
        if (step != CUT) {
            for (BlockPos pos : mounts)
                if (sliced(pos)) {
                    GlStateManager.pushMatrix();
                    IBlockState state = model.getBlockState(pos);
                    RenderElectrodeProxy.aim(state, pos, StfrStructureTemplate.CENTER, pos.getX() - 14.5,
                            pos.getY() - 14.5, pos.getZ() - 14.5, 0);
                    GlStateManager.translate(-pos.getX(), -pos.getY(), -pos.getZ());
                    Tessellator tess = Tessellator.getInstance();
                    tess.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
                    renderer.getBlockModelRenderer().renderModelFlat(model, renderer.getModelForState(state), state,
                            pos, tess.getBuffer(), false, 0L);
                    tess.draw();
                    GlStateManager.popMatrix();
                }
            for (BlockPos pos : slots)
                if (sliced(pos) && (sim == null || sim.amounts[side(pos)] > 0))
                    RenderFuelSlot.renderCapsule(model.getBlockState(pos), capsule, pos.getX() - 14.5,
                            pos.getY() - 14.5, pos.getZ() - 14.5, 0);
            boolean physical = step == FEED || step == ROTOR || step == STABILIZER || step == START;
            float opacity = physical ? 1 : .14f;
            if (step == START)
                opacity = -1;
            if (sim != null && startup == 0) {
                /* unformed */ } else if (shutdownTick >= 0)
                RenderReactorCore.previewShutdown(shutdownTick, time * .5, electrodes);
            else if (sim != null)
                RenderReactorCore.simulator(startup, time * .5, sim.glow(), sim.shield() / 100, electrodes);
            else
                RenderReactorCore.preview(startup, time * .5, opacity, physical ? electrodes : Collections.emptyList());
        }
        GlStateManager.popMatrix();
    }

    private static final int CYAN = 0x5aeaff, AMBER = 0xffbb53, PINK = 0xff7967, WHITE = 0xfff6d2;
    private BufferBuilder points;

    private void dot(double x, double y, double radius, int rgb, int alpha) {
        int r = rgb >> 16, g = rgb >> 8 & 255, b = rgb & 255;
        points.pos(x - radius, y - radius, 0).color(r, g, b, alpha).endVertex();
        points.pos(x - radius, y + radius, 0).color(r, g, b, alpha).endVertex();
        points.pos(x + radius, y + radius, 0).color(r, g, b, alpha).endVertex();
        points.pos(x + radius, y - radius, 0).color(r, g, b, alpha).endVertex();
    }

    private void stream(double x, double y, double endX, double endY, int color, int count) {
        for (int i = 0; i < count; i++) {
            double along = (time / 57 + i / (double) count) % 1;
            double px = x + (endX - x) * along, py = y + (endY - y) * along;
            dot(px, py, 2.4, color, 50);
            dot(px, py, 1.15, color, 248);
        }
    }

    private void diagram() {
        GlStateManager.pushMatrix();
        GlStateManager.translate(119, 111, 0);
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        points = Tessellator.getInstance().getBuffer();
        points.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float p = change(time);
        double radius = zoom * 1.2;
        if (step == FEED || step == INPUT) {
            for (BlockPos slot : slots)
                if (sliced(slot)) {
                    for (int i = 0; i < 32; i++) {
                        double angle = Math.PI * i / 16;
                        double r = ringRadius();
                        dot((slot.getX() - C) * zoom + r * Math.cos(angle), capsuleY(slot) + r * Math.sin(angle), .65,
                                AMBER, 235);
                    }
                }
        }
        if (step == FEED || step == INPUT || step == START && startup >= 615) {
            int count = step == INPUT || step == FEED ? 2 + Math.round(7 * p) : 6;
            for (BlockPos slot : slots)
                if (sliced(slot))
                    stream((slot.getX() - C) * zoom, capsuleY(slot), 0, 0, CYAN, count);
        }
        if (step != START && step != FEED) {
            int edge = CYAN;
            if (step == STRESS) {
                int load = shieldLoad(p);
                edge = load >= 100 ? PINK : load >= 85 ? AMBER : CYAN;
            }
            double phase = time * .023;
            if (step == OFFSET)
                phase = .065 * (time - 2 * accumulatedChange(time));
            if (step == SPEED || step == SPIN)
                phase += .023 * accumulatedChange(time);
            int alpha = step == FIELD ? (int) (255 - 140 * p) : 230;
            if (step == STRESS)
                alpha = (int) (230 - 6 * (100 - shieldStrength(time)));
            for (int i = 0; i < 120; i++) {
                double a = i * Math.PI / 60;
                if (step == FIELD && i % 4 < 3 * p)
                    continue;
                dot(radius * Math.cos(a), radius * Math.sin(a), .75, edge, alpha);
            }
            int count = step == PRESSURE ? 12 + Math.round(58 * p) : 36;
            for (int i = 0; i < count; i++) {
                double a = phase + i * 2.4;
                double r = radius * (.17 + .6 * ((i * 37) % 43) / 43.);
                int color = i % 3 == 0 ? AMBER : CYAN;
                if (step == TEMPERATURE || step == LASER)
                    color = p > .5 ? WHITE : PINK;
                if (step == SUPPRESS && i > 34 - 20 * p)
                    continue;
                if (step == PRODUCTS || step == MIX)
                    color = i < 36 * (.2 + .25 * p) ? AMBER : CYAN;
                dot(r * Math.cos(a), r * Math.sin(a), 1.05, color, 240);
            }
            if (step == SPIN || step == SPEED || step == OFFSET) {
                for (int i = 0; i < 22; i++) {
                    double a = phase * 2 - i * .055 * (step == OFFSET && p > .5 ? -1 : 1);
                    dot(radius * .9 * Math.cos(a), radius * .9 * Math.sin(a), 1.7, WHITE, 255 - i * 10);
                }
            }
            if (step == STABILIZER || step == LASER) {
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2;
                    stream(75 * Math.cos(a), 75 * Math.sin(a), 0, 0, step == LASER ? PINK : CYAN, 7);
                }
            }
            if (step == REGIONS || step == PERMEATE || step == VENT || step == TRANSFER || step == PRODUCTS
                    || step == GAS || step == HEAT || step == BALANCE)
                casing(p);
        }
        Tessellator.getInstance().draw();
        GlStateManager.enableTexture2D();
        GlStateManager.enableCull();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private void casing(float p) {
        boolean thermal = step == TRANSFER || step == HEAT || step == BALANCE;
        int count = step == VENT ? 46 - (int) (32 * p) : 18 + (int) (26 * p);
        if (step == REGIONS || thermal || step == GAS) {
            for (int i = 0; i < 140; i++) {
                double angle = Math.PI * i / 70;
                double r = zoom * 3.4;
                dot(r * Math.cos(angle), r * Math.sin(angle), .7, thermal ? PINK : AMBER, 200);
            }
        }
        for (int i = 0; i < count; i++) {
            double angle = i * 2.4 + time * .008;
            double radius = zoom * (1.55 + (i % 8) * .18);
            dot(radius * Math.cos(angle), radius * Math.sin(angle), 1, thermal ? PINK : AMBER, 205);
        }
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            double x = zoom * Math.cos(a), y = zoom * Math.sin(a);
            if (thermal || step == PERMEATE)
                stream(.65 * x, .65 * y, 3.3 * x, 3.3 * y, thermal ? PINK : AMBER, 2 + (int) (4 * p));
            if (step == VENT || step == BALANCE)
                stream(3 * x, 3 * y, 6 * x, 6 * y, step == VENT ? AMBER : CYAN, 2 + (int) (4 * p));
        }
    }
}
