package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;

public final class Troubleshooting {

    public record Topic(String page, int step) {

    }
    static final Topic[] TOPICS = {new Topic("network", 2), new Topic("displays", 1), new Topic("launch", 5),
            new Topic("launch", 6), new Topic("fuel", 6), new Topic("circuits", 2), new Topic("refuel", 3),
            new Topic("stability", 6), new Topic("shutdown", 1)};
    public static Topic topic(int index) {
        return TOPICS[index];
    }

    private final BookScreen book;
    private int selected;

    Troubleshooting(BookScreen book) {
        this.book = book;
    }

    void draw() {
        book.fit(book.tr("faultPick"), 23, 39, 192, 0x193949);
        for (int i = 0; i < TOPICS.length; i++) {
            int index = i;
            book.button(book.tr("faultName" + i), 23, 54 + 19 * i, 192, 17, i == selected, () -> selected = index);
        }
        book.fit("§l" + book.tr("faultName" + selected), 248, 39, 190, 0x193949);
        int y = 58;
        for (int i = 0; i < 3; i++) {
            book.text("0" + (i + 1), 248, y, 0xa95027, 1, false);
            for (String line : Minecraft.getMinecraft().fontRenderer
                    .listFormattedStringToWidth(book.tr("faultCheck" + selected + "_" + i), 168)) {
                book.text(line, 267, y, 0x41372e, 1, false);
                y += 11;
            }
            y += 9;
        }
        Topic target = TOPICS[selected];
        String key = target.page.equals("network") ? "net" : target.page;
        book.fit(book.tr(target.page) + "   /   " + (target.step + 1), 248, 190, 192, 0x193949);
        book.button(book.tr(key + "_stage" + target.step) + "  >", 248, 202, 192, 18, true,
                () -> book.followLesson(target.page, target.step));
    }
}
