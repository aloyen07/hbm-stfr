package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.book.lesson.CoolingLayout.Line.*;

import java.util.*;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.FluidDuctStandard;
import com.hbm.main.ResourceManager;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class CoolingScene implements StructureView.Scene {

    private final StructureView view = new StructureView(1);
    private final StructureView comparison = new StructureView(1);
    private final ReadingState tankCamera = new ReadingState();
    private final StructureView.Scene tanks = new StructureView.Scene() {

        public boolean visible(BlockPos p) {
            return true;
        }

        public void transform() {
        }

        public void details(BlockRendererDispatcher renderer) {
            for (int side : new int[]{-1, 1}) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(.5 + side * 9, .5, .5);
                GlStateManager.rotate(24, 1, 0, 0);
                GlStateManager.rotate(-28, 0, 1, 0);
                GlStateManager.translate(-.5, -1.5, -.5);
                tank(0, 0, 0, false, side < 0 ? COLD.color : HOT.color);
                GlStateManager.popMatrix();
            }
        }
    };

    void compareTanks() {
        tankCamera.zoom = 7f / 140;
        tankCamera.yaw = tankCamera.pitch = 0;
        comparison.draw(tankCamera, 23, 36, 192, 150, Collections.emptySet(), tanks);
    }

    private final ReadingState camera = new ReadingState();
    private final CoolingLayout plan = new CoolingLayout();
    private static final BlockPos TURBINE = new BlockPos(5, 0, 26);
    private final Set<BlockPos> built = new HashSet<>();
    private int phase;
    private float time, progress, open, flow;
    private float x, y, z;
    private boolean offline, draining, ramp, stopping;
    private int highlight;

    void mode(boolean offline, boolean draining, boolean ramp, boolean stopping, int highlight) {
        this.offline = offline;
        this.stopping = stopping;
        this.draining = draining;
        this.ramp = ramp;
        this.highlight = highlight;
    }

    private static final BlockPos HEATER = new BlockPos(19, 0, 21), TOWER = new BlockPos(-10, 0, 26);

    CoolingScene() {
        for (var cell : StfrStructureTemplate.cells())
            view.put(cell.localPos.subtract(StfrStructureTemplate.CENTER), cell.expected);
        for (BlockPos p : plan.pipes.keySet())
            view.put(p, ModBlocks.fluid_duct_neo.getDefaultState());
        view.put(HEATER, ModBlocks.heater_heatex.getStateFromMeta(15));
        view.put(TOWER, ModBlocks.machine_tower_small.getStateFromMeta(15));

    }

    void draw(int phase, float time, boolean assemble, float open, float flow, float cx, float cy, float cz, float zoom,
            float pitch, float yaw) {
        this.phase = phase;
        this.time = time;
        this.open = open;
        this.flow = flow;
        progress = assemble ? PanelLesson.ease((time - 18) / 65) : 1;
        // A new build step restarts the pipe animation, never the approach from the origin.
        x = cx;
        y = cy;
        z = cz;
        camera.zoom = zoom / 140;
        camera.pitch = pitch;
        camera.yaw = yaw;
        built.clear();
        for (var run : plan.runs) {
            if (run.phase() > phase)
                continue;
            var path = run.path();
            int n = path.size() - 2;
            if (run.phase() == phase)
                n = Math.round(progress * n);
            built.addAll(path.subList(1, n + 1));
        }
        view.draw(camera, 23, 36, 192, 150, Collections.emptySet(), this);
    }

    public void transform() {
        GlStateManager.translate(-x, -y, -z);
    }

    public boolean visible(BlockPos p) {
        if (plan.pipes.containsKey(p))
            return built.contains(p);
        if (p.equals(HEATER))
            return phase >= 5;
        if (p.equals(TOWER))
            return phase >= 7;
        return true;
    }

    private boolean link(BlockPos p, BlockPos neighbor) {
        return built.contains(neighbor)
                ? plan.pipes.get(p) == plan.pipes.get(neighbor)
                : plan.contacts.contains(neighbor);
    }

    public IBlockState renderState(StructureView v, BlockPos p, IBlockState state) {
        if (state.getBlock() != ModBlocks.fluid_duct_neo)
            return state.getActualState(v, p);
        return state.withProperty(FluidDuctStandard.POS_X, link(p, p.east()))
                .withProperty(FluidDuctStandard.NEG_X, link(p, p.west()))
                .withProperty(FluidDuctStandard.POS_Y, link(p, p.up()))
                .withProperty(FluidDuctStandard.NEG_Y, link(p, p.down()))
                .withProperty(FluidDuctStandard.POS_Z, link(p, p.south()))
                .withProperty(FluidDuctStandard.NEG_Z, link(p, p.north()));
    }

    static void bind(ResourceLocation texture) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
    }

    static void tank(int x, int y, int z, boolean side, int tint) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + .5, y, z + .5);
        if (side)
            GlStateManager.rotate(90, 0, 1, 0);
        bind(ResourceManager.tank_tex);
        ResourceManager.fluidtank.renderPart("Frame");
        bind(new ResourceLocation("hbm", "textures/models/tank/tank_NONE.png"));
        GlStateManager.color((tint >> 16) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, 1);
        ResourceManager.fluidtank.renderPart("Tank");
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private void industrialTurbine() {
        GlStateManager.pushMatrix();
        GlStateManager.translate(TURBINE.getX() + .5, TURBINE.getY(), TURBINE.getZ() + .5);
        GlStateManager.rotate(90, 0, 1, 0);
        bind(ResourceManager.industrial_turbine_tex);
        ResourceManager.industrial_turbine.renderPart("Turbine");
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 1.5, 0);
        GlStateManager.rotate(135, 0, 0, 1);
        GlStateManager.translate(0, -1.5, 0);
        ResourceManager.industrial_turbine.renderPart("Gauge");
        GlStateManager.popMatrix();
        GlStateManager.translate(0, 1.5, 0);
        GlStateManager.rotate(time * 4, 0, 0, -1);
        GlStateManager.translate(0, -1.5, 0);
        ResourceManager.industrial_turbine.renderPart("Flywheel");
        GlStateManager.popMatrix();
    }

    public void details(BlockRendererDispatcher renderer) {
        GlStateManager.disableCull();
        if (phase >= 6)
            industrialTurbine();
        if (phase >= 1)
            tank(-20, 0, 1, true, WATER.color);
        if (phase >= 2)
            tank(-1, 0, 20, false, STEAM.color);
        if (phase >= 3)
            tank(8, 17, 1, true, COLD.color);
        if (phase >= 4)
            tank(20, 0, 1, true, HOT.color);
        if (phase >= 5) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(19.5, 1, 21.5);
            bind(ResourceManager.boiler_tex);
            ResourceManager.boiler.renderAll();
            GlStateManager.popMatrix();
        }
        GlStateManager.disableTexture2D();
        for (var run : plan.runs) {
            if (run.phase() > phase || run.phase() == phase && progress < 1)
                continue;
            boolean secondary = run.line() == COLD || run.line() == HOT;
            var path = run.path();
            if (secondary && open < 1) {
                for (int i = 1; i < path.size() - 1; i++) {
                    double ice = 1 - open;
                    Vec3d center = new Vec3d(path.get(i)).add(.5, .5, .5);
                    cube(center, .14 + .17 * ice, 0x9dd8ef);
                    for (int j = 0; j < 7 * ice; j++) {
                        double angle = 2.4 * j + i;
                        cube(center.add(.29 * Math.cos(angle), .24 * Math.sin(angle), .09 * (j - 3)), .09, 0xedffff);
                    }
                }
            }
            if (offline && !(draining && run.line() == HOT) && !(stopping && time < 40))
                continue;
            if (secondary && (flow <= 0 || open <= 0) && !draining)
                continue;
            double age = secondary && ramp ? .5 * (time + ReactorIllustration.accumulatedChange(time)) : time;
            if (stopping && secondary)
                age = time - time * time / 80;
            boolean focus = highlight != 0 && run.phase() == highlight;
            double radius = focus ? Math.min(.46, 2.9 / (camera.zoom * 140)) : highlight == 0 ? .22 : .17;
            for (double d = (age * .055) % 2; d < path.size() - 1; d += 2) {
                int i = (int) d;
                Vec3d a = new Vec3d(path.get(i)), b = new Vec3d(path.get(i + 1));
                cube(a.add(b.subtract(a).scale(d - i)).add(.5, .5, .5), radius, run.line().color);
            }
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
    }

    static void cube(Vec3d p, double r, int color) {
        RenderGlobal.renderFilledBox(p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r, (color >> 16) / 255f,
                ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1);
    }
}
