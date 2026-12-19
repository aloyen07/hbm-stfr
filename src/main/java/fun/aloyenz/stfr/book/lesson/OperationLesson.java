package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;

import fun.aloyenz.stfr.sound.STFRSounds;

abstract class OperationLesson extends PanelLesson {

    final ReactorIllustration reactor;
    final int[] settings = new int[3];
    private boolean manual, warning;
    private int[] defaults;

    OperationLesson(BookScreen book, int count, ReactorIllustration reactor) {
        super(book, count);
        this.reactor = reactor;
    }

    public int duration(int step) {
        return 250;
    }

    public void leaving(int step, int direction) {
        manual = warning = false;
        defaults = null;
    }

    void example(int a, int b, int c) {
        if (defaults == null) {
            defaults = new int[]{a, b, c};
            System.arraycopy(defaults, 0, settings, 0, 3);
        }
    }

    void demonstrate(int index, int target, float time) {
        if (!manual && book.isAutoplay()) {
            int value = defaults[index];
            settings[index] = Math.round(value + (target - value) * ease((time - 30) / 105));
        }
    }

    int sliderValue(int row, int value) {
        return Math.round(value / 5f) * 5;
    }

    void resetExample() {
        manual = true;
        System.arraycopy(defaults, 0, settings, 0, 3);
    }

    void sliders(String... names) {
        for (int i = 0; i < names.length; i++) {
            int row = i, y = 200 - 25 * (names.length - i);
            book.fit(book.tr(names[i]), 251, y - 6, 77, 0x183747);
            book.slider(335, y, 72, settings[i], value -> {
                manual = true;
                settings[row] = sliderValue(row, value);
            });
            book.fit(settings[i] + "%", 415, y - 5, 23, 0x93401d);
        }
        book.button(book.tr("reset"), 251, 202, 78, 15, false, this::resetExample);
        book.fit(book.tr("opExample"), 337, 206, 99, 0x754226);
    }

    void beep() {
        Minecraft.getMinecraft().getSoundHandler()
                .playSound(PositionedSoundRecord.getRecord(STFRSounds.ALARM_BEEP, 1, .19f));
    }

    void status(boolean bad, String key) {
        if (bad && !warning && manual)
            beep();
        warning = bad;
        box(35, 160, 168, 18, 0x0b202b);
        label(book.tr(key), 119, 165, bad ? RED : GREEN);
    }

    void bar(String key, int y, int value, int color, String reading) {
        book.fit(book.tr(key), 38, y, 94, WHITE);
        book.fit(reading, 138, y, 64, color);
        box(38, y + 13, 163, 6, 0x0b232d);
        box(38, y + 13, Math.max(0, Math.min(163, Math.round(value * 1.63f))), 6, color);
    }

    void note(String key, int y, int color) {
        for (String line : Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(book.tr(key), 184)) {
            book.text(line, 250, y, color, 1, false);
            y += 11;
        }
    }
}
