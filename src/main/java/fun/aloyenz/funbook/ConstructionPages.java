package fun.aloyenz.funbook;

import static fun.aloyenz.funbook.BookScreen.Hit;
import static fun.aloyenz.funbook.BookScreen.INK;
import static fun.aloyenz.funbook.BookScreen.NAVY;
import static fun.aloyenz.funbook.BookScreen.RED;

import java.util.Collections;
import java.util.Set;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;

final class ConstructionPages {

    private final BookScreen screen;

    ConstructionPages(BookScreen screen) {
        this.screen = screen;
    }

    void materials() {
        screen.pages.article(2, 23);
        int count = screen.guide.materials.size();
        int last = Math.max(0, (count - 1) / 6);
        screen.state.materialsPage = MathHelper.clamp(screen.state.materialsPage, 0, last);
        int ready = 0;
        for (Construction.Material m : screen.guide.materials)
            if (screen.state.checked.contains(m.id()))
                ready++;
        screen.text("§l" + screen.tr("bill") + "  " + ready + "/" + count, 248, 38, NAVY, 1, false);
        for (int i = 0; i < 6 && i + screen.state.materialsPage * 6 < count; i++) {
            Construction.Material m = screen.guide.materials.get(i + screen.state.materialsPage * 6);
            int y = 55 + i * 25;
            boolean checked = screen.state.checked.contains(m.id());
            screen.button(checked ? "x" : "", 248, y + 2, 13, 13, checked, () -> {
                if (!screen.state.checked.remove(m.id()))
                    screen.state.checked.add(m.id());
            });
            screen.pages.icon(m.stack(), 266, y);
            int color = screen.inside(286, y - 2, 154, 22) ? RED : checked ? 0x55735a : INK;
            screen.fit(m.stack().getDisplayName(), 287, y, 152, color);
            int max = m.stack().getMaxStackSize(), n = m.count();
            String stacks = n >= max
                    ? "   (" + n / max + " " + screen.tr("stacks") + (n % max == 0 ? "" : " + " + n % max) + ")"
                    : "";
            screen.text("×" + n + stacks, 287, y + 10, NAVY, .9f, false);
            Gui.drawRect(248, y + 20, 440, y + 21, 0x55937948);
            screen.hits.add(new Hit(286, y - 2, 154, 22, () -> showMaterial(m)));
        }
        if (screen.state.materialsPage > 0)
            screen.button("<", 248, 209, 20, 14, true, () -> screen.state.materialsPage--);
        screen.text((screen.state.materialsPage + 1) + " / " + (last + 1), 343, 212, INK, 1, true);
        if (screen.state.materialsPage < last)
            screen.button(">", 420, 209, 20, 14, true, () -> screen.state.materialsPage++);
    }

    private void showMaterial(Construction.Material m) {
        screen.state.highlight = m.id();
        screen.state.selected = m.positions().stream().min(BlockPos::compareTo).get().toLong();
        screen.state.group = true;
        screen.state.mode = 0;
        reset();
        screen.open("structure");
    }

    void select(BlockPos pos, boolean group) {
        screen.state.highlight = null;
        screen.state.selected = pos == null ? null : pos.toLong();
        screen.state.group = group;
        screen.playing = false;
    }

    private int paragraph(String value, int y) {
        for (String line : screen.font().listFormattedStringToWidth(value, 190)) {
            screen.text(line, 23, y, INK, 1, false);
            y += 10;
        }
        return y + 3;
    }

    private void card(BlockPos pos, Construction.Part part) {
        screen.pages.icon(part.stack(), 24, 39);
        int y = 38;
        for (String line : screen.font().listFormattedStringToWidth(part.stack().getDisplayName(), 164)) {
            screen.text(line, 46, y, NAVY, 1, false);
            y += 10;
        }
        int c = screen.model.size / 2;
        y = Math.max(61, y + 3);
        screen.text("X " + (pos.getX() - c) + "   Y " + (pos.getY() - c) + "   Z " + (pos.getZ() - c) + "     ×"
                + part.positions().size(), 23, y, RED, 1, false);
        y = paragraph(screen.tr(part.purpose()), y + 13);
        String direction = part.orientation();
        for (String word : direction.split(", "))
            if (screen.book.strings.has(word))
                direction = direction.replace(word, screen.tr(word));
        if (!direction.isEmpty()) {
            screen.fit(screen.tr("orientation") + " " + direction, 23, y, 192, NAVY);
            y += 11;
        }
        y = paragraph(screen.tr(part.wand()), y);
        if (!part.operations().isEmpty()) {
            screen.pages.icon(part.source(), 24, y);
            screen.fit(screen.tr("base") + " " + part.source().getDisplayName(), 46, y + 4, 165, INK);
            y += 21;
            int step = 1;
            for (Construction.Operation op : part.operations()) {
                screen.text(step++ + ". " + screen.tr(op.verb()), 23, y + 4, RED, .92f, false);
                screen.pages.icon(op.tool(), 89, y);
                int x = 114;
                for (ItemStack cost : op.costs()) {
                    screen.pages.icon(cost, x, y);
                    screen.text("×" + cost.getCount(), x + 18, y + 4, INK, .9f, false);
                    x += 39;
                }
                y += 21;
            }
        } else {
            paragraph(screen.tr("place"), y + 3);
        }
        screen.button(screen.tr("back"), 23, 206, 93, 16, false, () -> select(null, false));
        screen.button(screen.tr("materials"), 120, 206, 95, 16, true, () -> screen.open("materials"));
    }

    void structure() {
        Set<BlockPos> outline = Collections.emptySet();
        BlockPos pos = screen.state.selected == null ? null : BlockPos.fromLong(screen.state.selected);
        Construction.Part part = screen.guide.parts.get(pos);
        if (part == null) {
            screen.pages.article(3, 23);
        } else {
            card(pos, part);
            outline = screen.state.group ? part.positions() : Collections.singleton(pos);
            if (screen.state.highlight != null)
                for (Construction.Material m : screen.guide.materials)
                    if (screen.state.highlight.equals(m.id()))
                        outline = m.positions();
        }
        screen.image("grid", 248, 36, 192, 150);
        int factor = new ScaledResolution(screen.client()).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) ((screen.left + 250 * screen.scale) * factor),
                screen.client().displayHeight - (int) ((screen.top + 184 * screen.scale) * factor),
                (int) (188 * screen.scale * factor), (int) (146 * screen.scale * factor));
        try {
            screen.model.draw(screen.state, 248, 36, 192, 150, outline);
        } finally {
            GL11.glPopAttrib();
        }
        screen.text(
                screen.state.mode == 0
                        ? screen.tr("plate") + "   " + screen.model.size + "³"
                        : screen.tr("layer") + " " + screen.state.layer + "/" + screen.model.size,
                254, 43, 0xf5dfae, .85f, false);
        screen.button(screen.playing ? "II" : ">", 416, 42, 17, 14, true, () -> {
            if (!screen.playing && screen.state.mode == 0) {
                screen.state.mode = 1;
                screen.state.layer = 1;
            }
            screen.playing = !screen.playing;
        });
        screen.button(screen.tr("all"), 248, 190, 34, 15, screen.state.mode == 0, () -> {
            screen.state.mode = 0;
            screen.playing = false;
        });
        screen.button(screen.tr("upto"), 285, 190, 47, 15, screen.state.mode == 1, () -> screen.state.mode = 1);
        screen.button(screen.tr("slice"), 335, 190, 40, 15, screen.state.mode == 2, () -> screen.state.mode = 2);
        screen.button("-", 378, 190, 17, 15, false, () -> step(-1));
        screen.button("+", 398, 190, 17, 15, false, () -> step(1));
        screen.button("R", 418, 190, 22, 15, false, this::reset);
        screen.text(screen.tr("hint"), 248, 213, INK, .95f, false);
    }

    void reset() {
        screen.state.dx = screen.state.dy = 0;
        screen.state.yaw = 35;
        screen.state.pitch = 28;
        screen.state.zoom = 1;
    }

    void step(int d) {
        if (screen.state.mode == 0)
            screen.state.mode = 1;
        screen.state.layer = MathHelper.clamp(screen.state.layer + d, 1, screen.model.size);
    }
}
