package fun.aloyenz.stfr.client.render.monitor;

import static fun.aloyenz.stfr.client.render.monitor.StfrMonitorGraphics.*;

import java.util.Locale;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.nbt.NBTTagCompound;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorDisplay;

final class StfrFuelMonitorPanel {

    private StfrFuelMonitorPanel() {
    }

    static void render(FontRenderer font, NBTTagCompound data, StfrMonitorDisplay mode) {
        title(font, mode, CYAN);
        String[] directions = mode == StfrMonitorDisplay.FUEL_HORIZONTAL
                ? new String[]{"north", "east", "south", "west"}
                : new String[]{"up", "down"};
        NBTTagCompound inputs = data.getCompoundTag("fuelInputs");
        int spacing = directions.length == 4 ? 15 : 29;
        for (int i = 0; i < directions.length; i++) {
            String direction = directions[i];
            NBTTagCompound row = inputs.getCompoundTag(direction);
            int y = 19 + i * spacing;
            boolean selected = row.getBoolean("selected");
            if (selected)
                rect(3, y - 2, 217, y + 13, CYAN);
            rect(4, y - 1, 216, y + 12, 0x07151D);
            rect(6, y - 1, 20, y + 13, 0xFFFFFF);
            small(font, row.getInteger("input") + "%", 13, y + 4, 0x000000, 12);
            text(font, direction.substring(0, 1).toUpperCase(Locale.ROOT), 36, y + 2, selected ? CYAN : TEXT, 9);
            String status = row.getString("status");
            if (!status.isEmpty()) {
                text(font, status, 49, y + 2, "NO SIGNAL".equals(status) ? RED : AMBER, 162);
                continue;
            }
            int color = row.getInteger("fuelColor");
            String symbol = row.getString("fuelSymbol");
            int capacity = row.getInteger("capacity"), remaining = row.getInteger("remaining");
            bar(49, y, 137, 11, capacity <= 0 ? 0 : (double) remaining / capacity, color);
            small(font, remaining + " / " + capacity + " mB", 117, y + 3, 0xFFFFFF, 130);
            rect(200, y - 1, 214, y + 13, color);
            small(font, symbol, 207, y + 4, 0xFFFFFF, 12);
        }
    }

    private static void small(FontRenderer font, String value, int x, int y, int color, int width) {
        float scale = Math.min(.75F, (float) width / Math.max(1, font.getStringWidth(value)));
        labels.add(() -> {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, .05);
            GlStateManager.scale(scale, scale, 1);
            font.drawString(value, -font.getStringWidth(value) / 2F, 0, color, false);
            GlStateManager.popMatrix();
        });
    }
}
