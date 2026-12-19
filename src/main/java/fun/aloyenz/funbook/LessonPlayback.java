package fun.aloyenz.funbook;

import static fun.aloyenz.funbook.BookScreen.GOLD;
import static fun.aloyenz.funbook.BookScreen.INK;
import static fun.aloyenz.funbook.BookScreen.Lesson;
import static fun.aloyenz.funbook.BookScreen.NAVY;
import static fun.aloyenz.funbook.BookScreen.RED;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;

final class LessonPlayback {

    private final BookScreen screen;

    LessonPlayback(BookScreen screen) {
        this.screen = screen;
    }

    boolean inLesson() {
        return screen.lessons.containsKey(screen.state.page) || screen.on("network") || screen.on("analyzer");
    }

    Lesson lesson() {
        return screen.lessons.getOrDefault(screen.state.page, screen.on("network") ? screen.network : screen.analyzer);
    }

    int stage() {
        return screen.state.lessonSteps.getOrDefault(screen.state.page,
                screen.on("network") ? screen.state.networkStep : screen.state.sceneStep);
    }

    boolean lastStage() {
        return stage() == lesson().stages() - 1;
    }

    int playbackTicks;
    int elapsed = 100;
    boolean autoplay, paused;
    float partialTick;

    void advanceLesson(int direction) {
        screen.sliderDrag = null;
        lesson().leaving(stage(), direction);
        lesson().stop();
        autoplay = false;
        paused = false;
        playbackTicks = 0;
        int next = Math.max(0, (stage() + direction) % lesson().stages());
        if (screen.lessons.containsKey(screen.state.page))
            screen.state.lessonSteps.put(screen.state.page, next);
        else if (screen.on("network"))
            screen.state.networkStep = next;
        else
            screen.state.sceneStep = next;
        elapsed = direction < 0 && !lesson().replayFromStart() ? 190 : 0;
    }

    private void togglePlayback() {
        if (autoplay) {
            autoplay = false;
            paused = true;
            lesson().stop();
            return;
        }
        if (!paused && lastStage())
            advanceLesson(1);
        if (!paused) {
            playbackTicks = 0;
            if (lesson().replayFromStart())
                elapsed = 0;
        }
        paused = false;
        autoplay = true;
    }

    void demonstration() {
        screen.image("grid", 23, 36, 192, 150);
        float time = elapsed + (paused ? 0 : partialTick);
        int factor = new ScaledResolution(screen.client()).getScaleFactor();
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) ((screen.left + 25 * screen.scale) * factor),
                screen.client().displayHeight - (int) ((screen.top + 184 * screen.scale) * factor),
                (int) (188 * screen.scale * factor), (int) (146 * screen.scale * factor));
        try {
            lesson().draw(stage(), time);
        } finally {
            GL11.glPopAttrib();
        }
        screen.text((stage() + 1) + " / " + lesson().stages(), 30, 43, GOLD, 1, false);
        if (autoplay || paused) {
            float remaining = 1 - (playbackTicks + (paused ? 0 : partialTick)) / lesson().duration(stage());
            Gui.drawRect(24, 200, 214, 203, 0xffbaa781);
            Gui.drawRect(24, 200, 24 + Math.round(190 * remaining), 203, 0xff286070);
        }
        screen.text(screen.tr("sceneHint"), 119, 190, INK, .9f, true);
        screen.button("<", 23, 205, 32, 17, false, () -> advanceLesson(-1));
        screen.button(screen.tr(autoplay ? "pauseScene" : "playScene"), 60, 205, 118, 17, true, this::togglePlayback);
        screen.button(">", 183, 205, 32, 17, false, () -> advanceLesson(1));
        String prefix = screen.lessons.containsKey(screen.state.page)
                ? screen.state.page + "_"
                : screen.on("network") ? "net_" : "";
        int y = 41;
        for (String line : screen.font().listFormattedStringToWidth("§l" + screen.tr(prefix + "stage" + stage()),
                188)) {
            screen.text(line, 248, y, NAVY, 1, false);
            y += 11;
        }
        y += 6;
        for (String line : screen.font().listFormattedStringToWidth(screen.tr(prefix + "lesson" + stage()), 185)) {
            screen.text(line, 248, y, INK, 1, false);
            y += 11;
        }
        if (screen.lessons.containsKey(screen.state.page)) {
            lesson().overlay(stage(), time);
            return;
        }
        if (screen.on("network")) {
            for (int i = 0; i < 3; i++) {
                int center = 280 + 64 * i;
                lessonItem(screen.network.item(i), center, 174, 0, screen.tr("net_item" + i), center);
            }
            return;
        }
        lessonItem(screen.analyzer.item(0), 296, 174, 0, screen.tr("analyzer"), 296);

        float flight = 0, angle = 0;
        if (lastStage() && time < 38) {
            float t = MathHelper.clamp(Math.min((time - 6) / 10, (38 - time) / 15), 0, 1);
            flight = t * t * (3 - 2 * t);
            angle = time < 6 ? (float) Math.sin(time * 3) * 12 : -115 * flight;
        }
        lessonItem(screen.analyzer.item(1), 392 - 255 * flight, 174 - 63 * flight - 85 * flight * (1 - flight), angle,
                screen.tr("toolName"), 392);
    }

    private void lessonItem(ItemStack stack, float x, float y, float angle, String label, int home) {
        int labelY = screen.on("network") ? 202 : 208;
        for (String line : label.split("\n")) {
            screen.text(line, home, labelY, RED,
                    Math.min(1, (screen.on("network") ? 61f : 91f) / screen.font().getStringWidth(line)), true);
            labelY += 10;
        }
        int left = Math.round(x) - 24, top = Math.round(y) - 24;
        screen.pages.recipeLink(stack, left, top, 48);
        if (screen.inside(left, top, 48, 48))
            Gui.drawRect(left, top, left + 48, top + 48, 0x55d6ac67);
        screen.sprite(stack, x, y, 48, angle, false);
    }
}
