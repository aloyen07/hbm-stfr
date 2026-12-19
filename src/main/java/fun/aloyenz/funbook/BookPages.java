package fun.aloyenz.funbook;

import static fun.aloyenz.funbook.BookScreen.Hit;
import static fun.aloyenz.funbook.BookScreen.INK;
import static fun.aloyenz.funbook.BookScreen.NAVY;
import static fun.aloyenz.funbook.BookScreen.RED;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;

final class BookPages {

    private final BookScreen screen;

    BookPages(BookScreen screen) {
        this.screen = screen;
    }

    String number(int index) {
        return index < 10 ? "0" + index : Integer.toString(index);
    }

    void contents() {
        int rows = (screen.book.pages.size() - 1) / 2;
        int pitch = 188 / rows;
        for (int i = 2; i < screen.book.pages.size(); i++) {
            String id = screen.book.pages.get(i);
            int x = i - 2 < rows ? 23 : 248;
            int y = 37 + (i - 2) % rows * pitch;
            screen.numbered(number(i - 1), screen.tr(id), x, y, 192, pitch - 1, screen.focusContents && i == 2,
                    () -> screen.open(id));
        }
    }

    void article(int i, int x) {
        String[] paragraphs = screen.book.articles[i].trim().split("\n", 2);
        String heading = "§l" + paragraphs[0].replaceFirst("^# ", "");
        screen.text(heading, x, 42, NAVY, Math.min(1.4f, 190f / screen.font().getStringWidth(heading)), false);
        int y = 65;
        for (String para : paragraphs[1].split("\n\n")) {
            int marker = para.lastIndexOf("](");
            String target = para.startsWith("[") && marker > 0 && para.endsWith(")")
                    ? para.substring(marker + 2, para.length() - 1)
                    : "";
            boolean link = screen.book.pages.contains(target);
            String body = link ? para.substring(1, marker) : para;
            for (String line : screen.font().listFormattedStringToWidth(body, 184)) {
                int color = INK;
                if (link) {
                    int width = Math.round(screen.font().getStringWidth(line) * 1.03f);
                    color = screen.inside(x, y, width, 10) ? RED : NAVY;
                    screen.hits.add(new Hit(x, y, width, 10, () -> screen.open(target)));
                }
                screen.text(link ? "§n" + line : line, x, y, color, 1.03f, false);
                y += 10;
            }
            y += 4;
        }
        if (screen.debug && y > (i == 2 ? 208 : 228))
            screen.text("OVERFLOW", x + 125, 33, RED, .8f, false);
    }

    void icon(ItemStack stack, int x, int y) {
        if (stack.isEmpty())
            return;
        boolean hover = screen.inside(x, y, 17, 17);
        Gui.drawRect(x - 1, y - 1, x + 17, y + 17, hover ? 0xffd6ac67 : 0x303b3521);
        GlStateManager.color(1, 1, 1, 1);
        RenderHelper.enableGUIStandardItemLighting();
        screen.items().renderItemAndEffectIntoGUI(stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        recipeLink(stack, x, y, 17);
    }

    void recipeLink(ItemStack stack, int x, int y, int size) {
        if (screen.inside(x, y, size, size))
            screen.tooltip = stack;
        screen.hits.add(new Hit(x, y, size, size, () -> {
            if (Construction.recipes != null) {
                ItemStack copy = stack.copy();
                copy.setCount(1);
                Construction.recipes.accept(copy);
            }
        }));
    }
}
