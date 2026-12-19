package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import java.util.Collections;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.energy.BlockCable;
import com.hbm.items.machine.ItemBatteryPack;
import com.hbm.main.ResourceManager;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelSign;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.block.logic.BlockLogicMainframe;
import fun.aloyenz.stfr.client.render.monitor.RenderLogicMonitor;

/** Block coordinates are relative to the central device. */
final class PanelBuild implements StructureView.Scene {

    private final StructureView view = new StructureView(1);
    private final ReadingState camera = new ReadingState();
    private ModelSign sign;
    private float centerX, centerY, centerZ;
    private int screens;
    private String[] readings;
    private boolean socket;

    void powerLine() {
        socket = true;
        for (int x = -1; x <= 1; x++)
            place(x, 0, 0, ModBlocks.red_cable);
        place(2, 0, 0, MULTI_FLUID_PORT);
    }

    void reset() {
        view.clear();
        socket = false;
        readings = null;
        screens = 0;
        centerX = centerY = centerZ = 0;
    }

    void place(int x, int y, int z, Block block) {
        IBlockState state = block.getDefaultState();
        if (block == MAINFRAME)
            state = state.withProperty(BlockLogicMainframe.FACING, EnumFacing.SOUTH);
        view.put(new BlockPos(x, y, z), state);
    }

    void networkDevice(Block device, boolean powered, float time) {
        place(-2, 0, 0, MAINFRAME);
        for (int i = -1; i < 2; i++)
            if (time >= 8 * (i + 1))
                place(i, 0, 0, DATA_CABLE);
        place(2, 0, 0, device);
        if (device == AUTOPILOT_3)
            view.put(new BlockPos(2, 1, 0),
                    Blocks.LEVER.getDefaultState().withProperty(BlockLever.FACING, BlockLever.EnumOrientation.UP_X)
                            .withProperty(BlockLever.POWERED, powered));
        draw(119, 103, 31, 17, 12);
    }

    void operatorPanel(boolean on, boolean pressed) {
        controls(true, on, true, pressed);
        place(1, 0, 0, DATA_CABLE);
        place(2, 0, 0, DATA_CABLE);
        place(3, 0, 0, MAINFRAME);
        draw(86, 119, 36, 25, 36);
    }

    void breakerPanel(int closed) {
        for (int i = 0; i < 15; i++) {
            int x = i % 5 - 2, y = 1 - i / 5;
            breaker(x, y, (closed & (1 << i)) != 0);
            place(x, y, -1, DATA_CABLE);
        }
    }

    private void breaker(int x, int y, boolean closed) {
        view.put(new BlockPos(x, y, 0), LOGIC_BREAKER.getDefaultState().withProperty(BlockLogicDevice.CLOSED, closed));
    }

    void dust(int x, int power) {
        view.put(new BlockPos(x, 0, 0),
                Blocks.REDSTONE_WIRE.getDefaultState().withProperty(BlockRedstoneWire.POWER, power));
    }

    void controls(boolean lever, boolean powered, boolean button, boolean pressed) {
        place(0, 0, 0, LOGIC_TRANSMITTER);
        if (lever)
            view.put(BlockPos.ORIGIN.up(),
                    Blocks.LEVER.getDefaultState().withProperty(BlockLever.FACING, BlockLever.EnumOrientation.UP_X)
                            .withProperty(BlockLever.POWERED, powered));
        if (button)
            view.put(BlockPos.ORIGIN.west(), Blocks.STONE_BUTTON.getDefaultState()
                    .withProperty(BlockButton.FACING, EnumFacing.WEST).withProperty(BlockButton.POWERED, pressed));
    }

    void topButton(boolean pressed) {
        view.put(BlockPos.ORIGIN.up(), Blocks.STONE_BUTTON.getDefaultState()
                .withProperty(BlockButton.FACING, EnumFacing.UP).withProperty(BlockButton.POWERED, pressed));
    }

    void focus(float x, float y, float z) {
        centerX = x;
        centerY = y;
        centerZ = z;
    }

    void draw(int x, int y, float scale, float pitch, float yaw) {
        camera.zoom = scale / 140;
        camera.pitch = pitch;
        camera.yaw = yaw;
        view.draw(camera, x - 96, y - 75, 192, 150, Collections.emptySet(), this);
    }

    public void transform() {
        GlStateManager.translate(-centerX, -centerY, -centerZ);
    }

    public boolean visible(BlockPos pos) {
        return true;
    }

    private boolean connects(BlockPos pos) {
        Block block = view.getBlockState(pos).getBlock();
        return block == STFR_ALARM || block == AUTOPILOT_3 || block == LOGIC_BREAKER || block == DATA_CABLE
                || block == MAINFRAME || block == LOGIC_RECEIVER || block == LOGIC_TRANSMITTER
                || block == MULTI_FLUID_PORT;
    }

    public IBlockState renderState(StructureView model, BlockPos pos, IBlockState state) {
        if (state.getBlock() == ModBlocks.red_cable)
            return state.withProperty(BlockCable.POS_X, true).withProperty(BlockCable.NEG_X, true);
        if (state.getBlock() != DATA_CABLE)
            return state.getActualState(model, pos);
        return state.withProperty(BlockCable.POS_X, connects(pos.east()))
                .withProperty(BlockCable.NEG_X, connects(pos.west())).withProperty(BlockCable.POS_Y, connects(pos.up()))
                .withProperty(BlockCable.NEG_Y, connects(pos.down()))
                .withProperty(BlockCable.POS_Z, connects(pos.south()))
                .withProperty(BlockCable.NEG_Z, connects(pos.north()));
    }

    void liveMonitors(String... values) {
        readings = values;
        screens = values.length;
    }

    void mount(int count) {
        screens = count;
    }

    public void details(BlockRendererDispatcher renderer) {
        if (socket) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(-2, 0, 1);
            var textures = Minecraft.getMinecraft().getTextureManager();
            textures.bindTexture(ResourceManager.battery_socket_tex);
            ResourceManager.battery_socket.renderPart("Socket");
            textures.bindTexture(ItemBatteryPack.EnumBatteryPack.BATTERY_QUANTUM.texture);
            ResourceManager.battery_socket.renderPart("Battery");
            GlStateManager.popMatrix();
        }
        if (screens == 0)
            return;
        if (sign == null)
            sign = new ModelSign();
        for (int i = 0; i < screens; i++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(i % 2, 1 - i / 2, 1);
            RenderLogicMonitor.wallPreview(sign, readings == null ? null : readings[i]);
            GlStateManager.popMatrix();
        }
    }
}
