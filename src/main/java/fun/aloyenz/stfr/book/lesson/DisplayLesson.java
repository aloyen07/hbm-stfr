package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;

import fun.aloyenz.stfr.client.render.monitor.StfrMonitorGraphics;
import fun.aloyenz.stfr.item.logic.ItemMonitorPresetWand;
import fun.aloyenz.stfr.logic.monitor.StfrMonitorLayouts;
import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;

final class DisplayLesson extends PanelLesson {

    private static final int[] FIRST = {6, 9, 17, 18};
    private final String[][] layouts = new String[ItemMonitorPresetWand.presetCount()][];
    private int temperature;
    private final String[] custom;

    DisplayLesson(BookScreen book) {
        super(book, 8);
        custom = book.tr("customScreen").split("\n");
        stage(0, frame, cable, rx);
        stage(1, rx, monitor);
        stage(2, monitor, modifier);
        targets(2, new Hit(28, 72, 108));
        stage(3, monitor, presets);
        targets(3, new Hit(24, 85, 84), new Hit(57, 169, 84), new Hit(90, 85, 141), new Hit(123, 169, 141));
        stage(4, monitor);
        stage(5, rx, monitor);
        stage(6, monitor, modifier);
        targets(6, new Hit(26, 75, 110));
        stage(7, rx, monitor, presets);
        int next = 0;
        for (int index : FIRST)
            layouts[next++] = StfrMonitorLayouts.lines(index + 1);
        for (int i = 0; i < layouts.length; i++) {
            boolean shown = false;
            for (int index : FIRST)
                if (index == i)
                    shown = true;
            if (!shown)
                layouts[next++] = StfrMonitorLayouts.lines(i + 1);
        }
    }

    private String sample(String key) {
        return switch (key) {
            case "STATE" -> book.tr("modeONLINE");
            case "FUEL" -> "35%";
            case "STEAM" -> "12k";
            case "CTEMP" -> Integer.toString(temperature);
            case "TURB" -> "6";
            case "CORE", "KEY", "BRK", "SHIELD" -> "ON";
            case "SSTATUS", "TBSTATUS", "REACT" -> "OK";
            case "FTYPE" -> "D + T";
            case "SFLUID" -> "Water";
            case "ERR", "SEAL", "SSTRESS", "SDRAIN", "SSTB" -> "0";
            case "WATER", "LUBE" -> "5200";
            case "TEMP" -> "240";
            case "RR" -> "1.2";
            default -> "42";
        };
    }

    private void screen(int x, int y, int width, int height, String[] lines) {
        box(x, y, width, height, 0x647683);
        box(x + 1, y + 1, width - 2, height - 2, 0x09171b);
        if (lines == null) {
            label(book.tr("noSignal"), x + width / 2, y + height / 2 - 4, RED);
            return;
        }
        int row = (height - 4) / 4;
        for (int i = 0; i < 4; i++) {
            String value = StfrMonitorText.expandValues(StfrMonitorLayouts.localize(lines[i], I18n::format),
                    this::sample);
            int pixels = Minecraft.getMinecraft().fontRenderer.getStringWidth(value);
            float scale = Math.min((row - 1) / 9f, (width - 5f) / Math.max(1, pixels));
            book.text(value, x + width / 2, y + 3 + i * row, i == 0 ? BLUE : WHITE, scale, true);
        }
    }

    private void wall(float time) {
        float zoom = ease(time / 54);
        for (int i = 0; i < layouts.length; i++) {
            int col = i % 6, row = i / 6;
            if (i < 4) {
                col = i % 2 + 2;
                row = i / 2 + 1;
            } else {
                int cell = i - 4;
                if (cell >= 8)
                    cell += 2;
                if (cell >= 14)
                    cell += 2;
                col = cell % 6;
                row = cell / 6;
                if (time < 22 + 3 * i)
                    continue;
            }
            int w = Math.round(83 - 54 * zoom), h = Math.round(56 - 27 * zoom);
            screen(119 + (col - 3) * w, 116 + (row - 2) * h, w - 2, h - 2, layouts[i]);
        }
    }

    void operatorRack(float time) {
        rack(1, time, true);
    }

    private void rack(int step, float time, boolean running) {
        build.reset();
        build.place(-2, 0, -1, MAINFRAME);
        for (int i = 0; i < 4; i++)
            build.place(i % 2, i / 2, 0, LOGIC_RECEIVER);
        if (step > 0 || time > 6)
            build.place(-1, 0, -1, DATA_CABLE);
        for (int i = 0; i < 4; i++) {
            if (step > 0 || time >= 12 + i * 7)
                build.place(i % 2, i / 2, -1, DATA_CABLE);
        }
        float turn = step == 0 ? ease((time - 44) / 50) : 1;
        float close = step == 1 ? ease(time / 24) : 0;
        build.focus(-.5f + close, .5f, -.5f + close * .5f);
        if (running)
            build.liveMonitors(book.tr("modeONLINE"), (820 + Math.round(3 * Math.sin(time / 12))) + " °C", "D   91%",
                    "H2O  80%");
        else if (step == 1)
            build.mount(Math.min(4, Math.max(0, (int) ((time - 12) / 14))));
        build.draw(119, 112, 34 + close * 12, 22 - 10 * close, 151 - 125 * turn);

    }

    private void graphics(float time) {
        if (time < 50) {
            device(monitor, 62, 111, 49);
            box(98, 74, 108, 68, 0x0b1922);
            box(102, 81, 100, 24, time >= 26 ? 0x285345 : 0x384a57);
            book.fit(I18n.format("gui.hbmstfr.monitor.display.thermal_balance"), 105, 88, 94, GREEN);
            book.fit(I18n.format("gui.hbmstfr.monitor.display.core"), 105, 119, 94, WHITE);
            return;
        }
        NBTTagCompound data = new NBTTagCompound();
        int[] history = new int[96];
        for (int i = 0; i < history.length; i += 2) {
            double t = (time + i * 2) / 14;
            history[i] = 68 + (int) (24 * Math.sin(t));
            history[i + 1] = 63 + (int) (18 * Math.sin(t - 1.2));
        }
        data.setIntArray("heatHistory", history);
        data.setDouble("heatIn", history[94]);
        data.setDouble("heatOut", history[95]);
        data.setBoolean("exists", true);
        data.setString("state", "ONLINE");
        data.setDouble("shield", 88);
        data.setDouble("temperature", temperature);
        data.setDouble("pressure", 121);
        data.setDouble("rpm", 2400);
        boolean thermal = (time - 50) % 150 < 85;
        box(29, 74, 180, 70, 0x647683);
        GlStateManager.pushMatrix();
        GlStateManager.translate(31, 76, 0);
        GlStateManager.scale(.8f, .8f, 1);
        StfrMonitorGraphics.preview(Minecraft.getMinecraft().fontRenderer, data, thermal, (long) time);
        GlStateManager.popMatrix();
        label(I18n.format("gui.hbmstfr.monitor.display." + (thermal ? "thermal_balance" : "core")), 119, 154, BLUE);
    }

    public void draw(int step, float time) {
        temperature = 820 + (int) (8 * Math.sin(time / 14));
        if (step <= 1) {
            rack(step, time, false);
        } else if (step == 3) {
            for (int i = 0; i < 4; i++) {
                int x = 36 + 84 * (i % 2), y = 60 + 57 * (i / 2);
                screen(x, y, 80, 51, time >= 24 + i * 33 ? layouts[i] : null);
            }
            int preset = FIRST[Math.min(3, (int) (time / 33))] + 1;
            book.fit(I18n.format("item.hbmstfr.monitor_preset_wand.preset." + preset), 76, 43, 128, GREEN);
        } else if (step == 2) {
            device(monitor, 62, 111, 49);
            box(98, 66, 108, 90, 0x0b1922);
            String[] modes = {"text", "core", "reaction"};
            for (int i = 0; i < modes.length; i++) {
                boolean chosen = i == 0 && time >= 28;
                box(102, 73 + 26 * i, 100, 21, chosen ? 0x285345 : 0x384a57);
                book.fit(I18n.format("gui.hbmstfr.monitor.display." + modes[i]), 105, 79 + 26 * i, 94,
                        chosen ? GREEN : WHITE);
            }
        } else if (step == 4) {
            for (int i = 0; i < 4; i++) {
                String line = custom[i];
                int length = Math.min(line.length(), Math.max(0, (int) time - 20 * i));
                box(47, 62 + i * 21, 144, 18, 0x0b1922);
                book.text(line.substring(0, length) + (length < line.length() && length > 0 ? "_" : ""), 53,
                        67 + i * 21, WHITE, 1, false);
            }
            label(I18n.format("gui.hbmstfr.monitor.variables"), 119, 155, BLUE);
        } else if (step == 5) {
            screen(45, 70, 148, 89, custom);
        } else if (step == 6)
            graphics(time);
        else
            wall(time);
    }
}
