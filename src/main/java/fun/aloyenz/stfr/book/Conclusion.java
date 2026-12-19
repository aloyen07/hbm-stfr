package fun.aloyenz.stfr.book;

import java.util.ArrayList;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

public final class Conclusion implements BookScreen.Spread {

    private final BookScreen book;
    private int offset;
    private long start;
    private static final int PAGE = 7, INK = 0x234354;

    Conclusion(BookScreen book) {
        this.book = book;
    }

    public void leave() {
        start = 0;
    }

    public void run() {
        book.fit("§l" + book.tr("farewell"), 23, 40, 192, INK);
        int y = 57;
        for (String line : Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(book.tr("letter"), 190)) {
            book.text(line, 23, y, 0x41372e, 1, false);
            y += 11;
        }
        book.fit("— " + book.tr("author"), 66, 145, 149, 0x38547a);
        book.image("note_" + book.language(), 28, 163, 180, 52);
        var missing = new ArrayList<String>();
        for (String page : book.chapters())
            if (book.missing(page) >= 0)
                missing.add(page);
        int total = book.chapters().size(), done = total - missing.size();
        book.fit("§l" + book.tr("course") + "   " + done + " / " + total, 248, 40, 192, INK);
        Gui.drawRect(248, 54, 440, 58, 0xffbba77b);
        Gui.drawRect(248, 54, 248 + 192 * done / total, 58, 0xff28745d);
        if (missing.isEmpty()) {
            book.fit(book.tr("completed"), 248, 69, 192, INK);
            stamp();
            book.button(book.tr("appendices") + "  >", 248, 200, 192, 18, true, () -> book.goTo("appendices"));
            return;
        }
        book.fit(book.tr("missed"), 248, 66, 192, INK);
        offset = Math.min(offset, (missing.size() - 1) / PAGE * PAGE);
        for (int i = offset; i < Math.min(offset + PAGE, missing.size()); i++) {
            String page = missing.get(i);
            String progress = (book.missing(page) + 1) + "/" + book.stageCount(page);
            book.numbered(progress, book.tr(page), 248, 80 + 17 * (i - offset), 192, 15, i == offset,
                    () -> book.resumeChapter(page));
        }
        if (offset > 0)
            book.button("<", 248, 204, 28, 16, false, () -> offset -= PAGE);
        book.text((offset / PAGE + 1) + " / " + ((missing.size() + PAGE - 1) / PAGE), 344, 208, INK, 1, true);
        if (offset + PAGE < missing.size())
            book.button(">", 412, 204, 28, 16, false, () -> offset += PAGE);
    }

    private void stamp() {
        long now = Minecraft.getSystemTime();
        if (start == 0)
            start = now;
        float t = Math.min(1, (now - start) / 420f);
        float size = 1 + .12f * (1 - t) - .12f * (float) Math.sin(t * Math.PI);
        GlStateManager.pushMatrix();
        GlStateManager.translate(344, 137 - 12 * (1 - t * t), 0);
        GlStateManager.rotate(-7, 0, 0, 1);
        GlStateManager.scale(size, size, 1);
        int ink = 0xff923d2a;
        stampFrame(ink);
        book.text("§l" + book.tr("stamp"), 0, -18, ink, 1.05f, true);
        book.text("§l" + book.tr("stamp2"), 0, -5, ink, 1, true);
        book.text("STFR   /   0047", 0, 10, ink, .9f, true);
        GlStateManager.popMatrix();
    }

    public static void stampFrame(int ink) {
        for (int i = 0; i < 2; i++) {
            int x = 79 - i * 4, y = 29 - i * 4, w = 2 - i;
            Gui.drawRect(-x, -y, x, -y + w, ink);
            Gui.drawRect(-x, y - w, x, y, ink);
            Gui.drawRect(-x, -y, -x + w, y, ink);
            Gui.drawRect(x - w, -y, x, y, ink);
        }
    }
}
