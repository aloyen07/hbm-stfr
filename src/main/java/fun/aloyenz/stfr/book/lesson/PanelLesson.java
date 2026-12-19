package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;
import static fun.aloyenz.stfr.item.STFRItems.*;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

abstract class PanelLesson implements BookScreen.Lesson {

    static final int GOLD = 0xffdf98, WHITE = 0xf1f6ea, BLUE = 0x63dfff, GREEN = 0x82efaf, RED = 0xff826c;
    final BookScreen book;
    final PanelBuild build = new PanelBuild();
    final ItemStack frame = new ItemStack(MAINFRAME), cable = new ItemStack(DATA_CABLE),
            tx = new ItemStack(LOGIC_TRANSMITTER), rx = new ItemStack(LOGIC_RECEIVER),
            port = new ItemStack(MULTI_FLUID_PORT), monitor = new ItemStack(LOGIC_MONITOR),
            meter = new ItemStack(NETWORK_LOAD_ANALYZER), modifier = new ItemStack(SIGNAL_MODIFIER),
            presets = new ItemStack(MONITOR_PRESET_WAND);
    private final ItemStack[][] inventory;
    private final Hit[][] actions;

    static final class Hit {

        final int tick, x, y;
        Hit(int tick, int x, int y) {
            this.tick = tick;
            this.x = x;
            this.y = y;
        }
    }

    PanelLesson(BookScreen book, int count) {
        this.book = book;
        inventory = new ItemStack[count][];
        actions = new Hit[count][];
    }

    void stage(int index, ItemStack... items) {
        inventory[index] = items;
    }

    void targets(int index, Hit... hits) {
        actions[index] = hits;
    }

    public int stages() {
        return inventory.length;
    }

    public void tick(int stage, int elapsed) {
        if (actions[stage] == null)
            return;
        for (Hit hit : actions[stage])
            if (hit.tick == elapsed) {
                Minecraft.getMinecraft().getSoundHandler()
                        .playSound(PositionedSoundRecord.getRecord(SoundEvents.BLOCK_ANVIL_LAND, 1, .35f));
            }
    }

    static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    void box(int x, int y, int w, int h, int color) {
        Gui.drawRect(x, y, x + w, y + h, color | 0xff000000);
    }

    void label(String text, int x, int y, int color) {
        book.text(text, x, y, color, .9f, true);
    }

    void device(ItemStack stack, int x, int y, float size) {
        book.sprite(stack, x, y, size, 0, false);
    }

    public void overlay(int stage, float time) {
        ItemStack[] items = inventory[stage];
        int spacing = 192 / items.length;
        for (int i = 0; i < items.length; i++) {
            int home = 248 + spacing * i + spacing / 2;
            float size = Math.min(40, spacing - 8) * ease((time - 2 * i) / 9);
            String name = items[i].getDisplayName().replace(" STFR", "").replace("STFR ", "");
            if (items[i] == tx)
                name = book.tr("txName");
            if (items[i] == rx)
                name = book.tr("rxName");
            if (items[i] == cable)
                name = book.tr("net_item1").replace('\n', ' ');
            if (items[i] == port)
                name = book.tr("portName");
            int y = 202;
            FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            int wrap = spacing + 8;
            for (String word : name.split(" "))
                wrap = Math.max(wrap, font.getStringWidth(word) + 1);
            for (String line : font.listFormattedStringToWidth(name, wrap)) {
                float scale = Math.min(.8f, (spacing - 2f) / Math.max(1, font.getStringWidth(line)));
                book.text(line, home, y, 0x974625, scale, true);
                y += 8;
            }
            if (i == items.length - 1 && actions[stage] != null)
                fly(items[i], home, size, time, actions[stage]);
            else
                book.sprite(items[i], home, 174, size, 0, true);
        }
    }

    // Hold at each target, then go directly to the next one.
    private void fly(ItemStack tool, int home, float size, float time, Hit[] hits) {
        int x = home, y = 174;
        for (int i = 0; i <= hits.length; i++) {
            Hit next = i < hits.length ? hits[i] : new Hit(hits[i - 1].tick + 28, home, 174);
            if (time < next.tick) {
                float f = ease((time - next.tick + 14) / 14);
                float angle = i == 0 ? -110 * f : i == hits.length ? -110 * (1 - f) : -110;
                book.sprite(tool, x + (next.x - x) * f, y + (next.y - y) * f - 60 * f * (1 - f), size, angle, true);
                return;
            }
            x = next.x;
            y = next.y;
        }
        book.sprite(tool, home, 174, size, 0, true);
    }
}
