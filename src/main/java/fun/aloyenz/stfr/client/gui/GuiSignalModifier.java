package fun.aloyenz.stfr.client.gui;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.client.config.GuiButtonExt;

import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.network.packet.StfrLogicPacket;

/** The transmitter and receiver edit only the clicked face. Monitors use GuiMonitorDisplay. */
public final class GuiSignalModifier extends GuiScreen {

    private static final int DONE = -1, BACK = -2, CLEAR = -3, REPEAT = -4, APPLY = -5;
    private final BlockPos pos;
    private final EnumFacing face;
    private final boolean transmitter;
    private StfrSignal selected;
    private TransmitterGroup group;
    private List<StfrSignal> choices;
    private boolean repeatEnabled;
    private String repeatText;
    private GuiTextField repeatField;
    private int top, panelWidth;

    public GuiSignalModifier(BlockPos pos, EnumFacing face, StfrSignal selected, boolean transmitter, int interval) {
        this.pos = pos;
        this.face = face;
        this.selected = selected;
        this.transmitter = transmitter;
        repeatEnabled = interval > 0;
        repeatText = Integer.toString(interval > 0 ? interval : 20);
    }

    private boolean categories() {
        return transmitter && group == null;
    }

    private void button(int id, int x, int y, int w, String text) {
        buttonList.add(new GuiButtonExt(id, x, y, w, 20, text));
    }

    @Override
    public void initGui() {
        if (repeatField != null)
            repeatText = repeatField.getText();
        repeatField = null;
        buttonList.clear();
        panelWidth = Math.min(360, width - 12);
        int left = (width - panelWidth) / 2;
        int half = (panelWidth - 4) / 2;
        choices = !transmitter
                ? Arrays.asList(StfrSignal.coolingOutputs())
                : group == null ? List.of() : group.commands;
        int count = categories() ? TransmitterGroup.values().length : choices.size();
        int rows = (count + 1) / 2;
        int step = Math.max(20, Math.min(24, (height - 56) / (rows + (categories() ? 2 : 0))));
        top = Math.max(2, (height - 54 - step * (rows + (categories() ? 2 : 0))) / 2);
        int y = top + 28;
        for (int i = 0; i < count; i++) {
            boolean active;
            String label;
            if (categories()) {
                TransmitterGroup entry = TransmitterGroup.values()[i];
                active = entry.commands.contains(selected);
                label = I18n.format(entry.key);
            } else {
                active = choices.get(i) == selected;
                label = I18n.format(choices.get(i).translationKey());
            }
            button(i, left + i % 2 * (half + 4), y + i / 2 * step, half, (active ? "[X] " : "") + label);
        }
        y += rows * step + 3;
        if (categories()) {
            button(REPEAT, left, y, panelWidth,
                    (repeatEnabled ? "[X] " : "[ ] ") + I18n.format("gui.hbmstfr.signal.repeat"));
            y += step;
            repeatField = new GuiTextField(0, fontRenderer, left + panelWidth - 144, y + 2, 72, 16);
            repeatField.setMaxStringLength(10);
            repeatField.setText(repeatText);
            repeatField.setValidator(text -> text.matches("[0-9]*"));
            button(APPLY, left + panelWidth - 66, y, 66, I18n.format("gui.hbmstfr.signal.apply"));
            y += step + 3;
            button(CLEAR, left, y, half, I18n.format("gui.hbmstfr.signal.clear"));
        } else if (group != null) {
            button(BACK, left, y, half, I18n.format("gui.back"));
        }
        button(DONE, transmitter ? left + half + 4 : left, y, transmitter ? half : panelWidth, I18n.format("gui.done"));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = I18n.format("gui.hbmstfr.signal.title_face", face.name());
        if (group != null)
            title += " / " + I18n.format(group.key);
        drawCenteredString(fontRenderer, title, width / 2, top, 0xFFFFFF);
        drawCenteredString(fontRenderer,
                I18n.format("gui.hbmstfr.signal.current", I18n.format(selected.translationKey())), width / 2, top + 13,
                0xA0D4DF);
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (repeatField != null) {
            drawString(fontRenderer, I18n.format("gui.hbmstfr.signal.repeat_ticks"), (width - panelWidth) / 2,
                    repeatField.y + 4, 0xFFFFFF);
            repeatField.drawTextBox();
        }
        if (group != null) {
            for (GuiButton b : buttonList)
                if (b.id >= 0 && b.isMouseOver() && fontRenderer.getStringWidth(b.displayString) > b.width - 6)
                    drawHoveringText(I18n.format(choices.get(b.id).translationKey()), mouseX, mouseY);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case DONE -> {
                mc.displayGuiScreen(null);
                return;
            }
            case BACK -> group = null;
            case REPEAT, APPLY -> {
                if (!saveRepeat(button.id == REPEAT ? !repeatEnabled : repeatEnabled))
                    return;
            }
            case CLEAR -> assign(StfrSignal.NONE);
            default -> {
                if (categories())
                    group = TransmitterGroup.values()[button.id];
                else
                    assign(choices.get(button.id));
            }
        }
        initGui();
    }

    private void assign(StfrSignal signal) {
        selected = signal;
        StfrLogicPacket.CHANNEL.sendToServer(new StfrLogicPacket(pos, face, signal));
    }

    private boolean saveRepeat(boolean enabled) {
        try {
            int ticks = Integer.parseInt(repeatField.getText());
            if (ticks < 1)
                return false;
            repeatEnabled = enabled;
            StfrLogicPacket.CHANNEL.sendToServer(StfrLogicPacket.repeat(pos, face, enabled ? ticks : 0));
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    @Override
    public void updateScreen() {
        if (repeatField != null)
            repeatField.updateCursorCounter();
    }

    @Override
    protected void keyTyped(char character, int key) throws IOException {
        if (key == 1 && group != null) {
            group = null;
            initGui();
            return;
        }
        if (repeatField != null && (key == 28 || key == 156)) {
            saveRepeat(repeatEnabled);
            return;
        }
        if (repeatField != null && repeatField.textboxKeyTyped(character, key))
            return;
        super.keyTyped(character, key);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        if (repeatField != null)
            repeatField.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
