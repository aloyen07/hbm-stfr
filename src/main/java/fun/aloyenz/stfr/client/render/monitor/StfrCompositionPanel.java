package fun.aloyenz.stfr.client.render.monitor;

import static fun.aloyenz.stfr.client.render.monitor.StfrMonitorGraphics.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorDisplay;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Component;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Entry;

final class StfrCompositionPanel {

    private StfrCompositionPanel() {
    }

    static void rows(FontRenderer font, NBTTagCompound data) {
        List<Entry> entries = entries(data);
        int page = StfrCoreComposition.page(data.getInteger("page"), entries.size());
        centeredText(font, (page + 1) + "/" + StfrCoreComposition.pages(entries.size()), 196, 4, TEXT, 34);
        if (entries.isEmpty()) {
            text(font, I18n.format("gui.hbmstfr.monitor.composition.empty"), 64, 52, DIM, 148);
            return;
        }
        double total = data.getDouble("total");
        for (int i = 0; i < StfrCoreComposition.PAGE_SIZE; i++) {
            int index = page * StfrCoreComposition.PAGE_SIZE + i;
            if (index >= entries.size())
                break;
            Entry entry = entries.get(index);
            int y = 43 + i * 9;
            fitted(font, label(entry), 64, y + 1, entry.color, 69, .8F);
            fitted(font, quantity(entry.amount) + " μ", 136, y + 1, TEXT, 43, .8F);
            bar(184, y + 3, 28, 3, total <= 0 ? 0 : entry.amount / total, entry.color);
        }
    }

    static void render(FontRenderer font, NBTTagCompound data) {
        title(font, StfrMonitorDisplay.COMPOSITION, CYAN);
        List<StfrCompositionSegments.Segment> segments = StfrCompositionSegments.build(entries(data));
        double total = data.getDouble("total");
        if (segments.isEmpty() || total <= 0) {
            bar(6, 23, 208, 18, 0, DIM);
            centeredText(font, "0 μ", 110, 28, TEXT, 200);
            centeredText(font, I18n.format("gui.hbmstfr.monitor.composition.empty"), 110, 58, TEXT, 208);
            return;
        }
        double x = 6;
        for (int i = 0; i < segments.size(); i++) {
            StfrCompositionSegments.Segment segment = segments.get(i);
            int color = segment.entry == null ? 0x607785 : segment.entry.color;
            double width = 208D * segment.amount / total;
            rect(x, 23, x + width, 41, color);
            double anchor = x + width / 2;
            int legend = 6 + i * 52;
            line(anchor, 42, anchor, 45 + i, color);
            line(anchor, 45 + i, legend + 24, 51, color);
            line(legend + 24, 51, legend + 24, 54, color);
            String name = segment.entry == null
                    ? I18n.format("gui.hbmstfr.monitor.composition.other")
                    : label(segment.entry);
            fitted(font, name, legend, 57, color, 48, .7F);
            fitted(font, quantity(segment.amount) + " μ", legend, 68, TEXT, 48, .8F);
            x += width;
        }
        String sum = quantity(total) + " μ";
        labels.add(() -> font.drawString(sum, 110 - font.getStringWidth(sum) / 2F, 28, 0xFFFFFF, true));
    }

    private static List<Entry> entries(NBTTagCompound data) {
        List<Entry> entries = new ArrayList<>();
        NBTTagList list = data.getTagList("entries", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            double amount = tag.getDouble("amount");
            if (!Double.isFinite(amount) || amount <= 0)
                continue;
            try {
                if (tag.hasKey("id"))
                    entries.add(new Entry(tag.getString("id"), tag.getString("symbol"), tag.getString("translationKey"),
                            tag.getString("name"), tag.getInteger("color"), amount));
                else
                    entries.add(new Entry(Component.valueOf(tag.getString("component")), amount));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return entries;
    }

    private static String label(Entry entry) {
        return I18n.hasKey(entry.translationKey) ? I18n.format(entry.translationKey) : entry.name;
    }

    private static String quantity(double amount) {
        return amount > 0 && amount < 1 ? String.format(Locale.ROOT, "%.2g", amount) : compact(amount);
    }

    private static void fitted(FontRenderer font, String value, int x, int y, int color, int width,
            float maximumScale) {
        float scale = Math.min(maximumScale, (float) width / Math.max(1, font.getStringWidth(value)));
        labels.add(() -> {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, .05);
            GlStateManager.scale(scale, scale, 1);
            font.drawString(value, 0, 0, color, false);
            GlStateManager.popMatrix();
        });
    }
}
