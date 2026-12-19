package fun.aloyenz.stfr.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.client.config.GuiButtonExt;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorDisplay;
import fun.aloyenz.stfr.network.packet.StfrLogicPacket;
import fun.aloyenz.stfr.network.packet.StfrMonitorDisplayPacket;

/** Presentation selection is separate from the saved four-line text editor. */
public final class GuiMonitorDisplay extends GuiScreen {

    private final BlockPos pos;
    private StfrMonitorDisplay selected;

    public GuiMonitorDisplay(BlockPos pos, StfrMonitorDisplay selected) {
        this.pos = pos;
        this.selected = selected;
    }

    private int top;

    public void initGui() {
        buttonList.clear();
        int count = StfrMonitorDisplay.values().length;
        int step = Math.max(14, Math.min(24, (height - 20) / (count + 1)));
        int buttonHeight = Math.min(20, step - 1);
        int panelWidth = Math.min(300, width - 12);
        top = Math.max(2, (height - 16 - step * (count + 1)) / 2);
        for (StfrMonitorDisplay mode : StfrMonitorDisplay.values())
            buttonList.add(new GuiButtonExt(mode.ordinal(), (width - panelWidth) / 2, top + 15 + mode.ordinal() * step,
                    panelWidth, buttonHeight,
                    (mode == selected ? "[X] " : "[ ] ") + I18n.format(mode.translationKey())));
        buttonList.add(new GuiButtonExt(10, width / 2 - 65, top + 16 + count * step, 130, buttonHeight,
                I18n.format("gui.hbmstfr.monitor.done")));
    }

    public void drawScreen(int x, int y, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, I18n.format("gui.hbmstfr.monitor.display.title"), width / 2, top, 0xFFFFFF);
        super.drawScreen(x, y, partialTicks);
    }

    protected void actionPerformed(GuiButton button) {
        if (button.id == 10) {
            mc.displayGuiScreen(null);
            return;
        }
        selected = StfrMonitorDisplay.values()[button.id];
        StfrLogicPacket.CHANNEL.sendToServer(new StfrMonitorDisplayPacket(pos, selected));
        initGui();
    }

    public boolean doesGuiPauseGame() {
        return false;
    }
}
