package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import java.util.Arrays;
import java.util.Locale;

import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemBatteryPack.EnumBatteryPack;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundEvent;

import fun.aloyenz.stfr.sound.STFRSounds;

final class StartupLesson extends PanelLesson {

    private final ReactorIllustration reactor;
    private final ReactorLesson motor;
    private final int[] sparks = new int[15];
    private int closed, ticks, pressed = -100, automatic, finishing;
    private boolean key;

    StartupLesson(BookScreen book, ReactorIllustration reactor) {
        super(book, 10);
        this.reactor = reactor;
        motor = new ReactorLesson(book, ReactorLesson.Chapter.inside, reactor);
        ItemStack breaker = new ItemStack(LOGIC_BREAKER);
        stage(1, new ItemStack(ModItems.battery_pack, 1, EnumBatteryPack.BATTERY_QUANTUM.ordinal()),
                new ItemStack(ModBlocks.machine_battery_socket), new ItemStack(ModBlocks.red_cable), port);
        stage(2, breaker, cable, frame);
        stage(4, tx, new ItemStack(Blocks.LEVER), new ItemStack(Blocks.STONE_BUTTON));
        stage(5, breaker);
        stage(6, tx, new ItemStack(Blocks.STONE_BUTTON));
    }

    public int duration(int stage) {
        return stage == 1 || stage == 5 ? 260 : 200;
    }

    public void stop() {
        motor.stop();
    }

    public void leaving(int stage, int direction) {
        // Finish skipped manual switches in the opening frames of confirmation.
        finishing = stage == 5 && direction > 0 ? 15 - Integer.bitCount(closed) : 0;
        if (finishing == 0)
            closed = 0;
        Arrays.fill(sparks, 0);
        key = false;
        automatic = ticks = 0;
        pressed = -100;
    }

    private void sound(SoundEvent event, float pitch) {
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getRecord(event, pitch, .3f));
    }

    private void lever() {
        key = !key;
        sound(SoundEvents.BLOCK_LEVER_CLICK, key ? .6f : .5f);
    }

    private void pulse() {
        if (ticks - pressed < 8)
            return;
        pressed = ticks;
        sound(SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, .6f);
    }

    private void close(int i) {
        if ((closed & (1 << i)) != 0)
            return;
        closed |= 1 << i;
        sparks[i] = ticks + 10;
        sound(STFRSounds.BREAKER_ARM, 1.5f);
    }

    public void tick(int step, int elapsed) {
        ticks++;
        if (step == 7)
            motor.tick(1, elapsed);
        if (book.isAutoplay()) {
            automatic++;
            if (step == 4 && automatic == 18 && !key)
                lever();
            if ((step == 4 || step == 6) && automatic == 50 && pressed < 0) {
                if (step == 4 && !key)
                    lever();
                pulse();
            }
            if (step == 5 && automatic >= 15 && automatic % 10 == 5 && automatic <= 155)
                close((automatic - 15) / 10);
        }
        if (step == 6 && ticks <= finishing)
            close(Integer.numberOfTrailingZeros(~closed));
        if (ticks - pressed == 8)
            sound(SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF, .5f);
        if (step == 4 && (ticks - pressed == 16 || ticks - pressed == 26 || ticks - pressed == 36))
            sound(SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, .7f);
    }

    private boolean completing() {
        return finishing > 0 && ticks < finishing + 12;
    }

    public boolean click(int step, int x, int y) {
        if (step == 5 && x >= 39 && x < 199 && y >= 63 && y < 159) {
            close((y - 63) / 32 * 5 + (x - 39) / 32);
            return true;
        }
        if ((step != 4 && step != 6) || completing() || (step == 4 && pressed >= 0 && ticks - pressed >= 10))
            return false;
        if (x >= 64 && x <= 108 && y >= 54 && y <= 104) {
            if (step == 4 && pressed < 0)
                lever();
            return true;
        }
        if (x >= 45 && x <= 78 && y >= 105 && y <= 145) {
            if ((step == 6 || key) && pressed < 0)
                pulse();
            return true;
        }
        return false;
    }

    private void wall(boolean wiring, float time) {
        build.breakerPanel(closed);
        if (wiring) {
            build.place(3, 0, -1, DATA_CABLE);
            build.place(4, 0, -1, MAINFRAME);
            build.focus(1, 0, -.5f);
            build.draw(119, 111, 21, 17, 15 + 145 * ease((time - 22) / 60));
            label("15 ×  " + book.tr("breakerName"), 119, 166, GOLD);
            return;
        }
        build.draw(119, 111, 32, 0, 0);
        for (int i = 0; i < 15; i++)
            if (sparks[i] > ticks) {
                float t = (10 - sparks[i] + ticks) / 10f;
                for (int j = 0; j < 9; j++) {
                    double a = j * 2.4;
                    int x = 55 + i % 5 * 32 + (int) (Math.cos(a) * t * 19);
                    int y = 79 + i / 5 * 32 + (int) (Math.sin(a) * t * 19 + 9 * t * t);
                    box(x, y, 2, 2, j % 2 == 0 ? GOLD : WHITE);
                }
            }
        int n = Integer.bitCount(closed);
        label(n + " / 15", 119, 44, n == 15 ? GREEN : GOLD);
        int seconds = 120 - Math.min(120, ticks / 20);
        if (n == 15)
            label(book.tr("powerReady"), 119, 166, GREEN);
        else
            label(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60), 119, 166, BLUE);
    }

    private void controls(int step) {
        if (step == 4 && pressed >= 0 && ticks - pressed >= 10) {
            int age = ticks - pressed - 10;
            reactor.drawLocking(age);
            int locked = Math.min(6, age / 5);
            for (int i = 0; i < 6; i++)
                box(90 + 10 * i, 155, 8, 5, i < locked ? GREEN : 0x547181);
            label(book.tr(locked == 6 ? "hatchesLocked" : "locking"), 119, 167, BLUE);
            return;
        }
        boolean on = step == 6 || key;
        build.operatorPanel(on, ticks - pressed < 8);
        label("KEY", 86, 56, on ? GREEN : GOLD);
        label("SSTB", 58, 147, pressed >= 0 ? GREEN : GOLD);
        if (step == 6)
            label(pressed >= 0 ? "SSTB  OK" : "15 / 15", 119, 166, GREEN);
    }

    private void restartSettings() {
        label(book.tr("launchAverage") + "   33%", 119, 59, GOLD);
        String[] sides = {"D", "U", "N", "S", "W", "E"};
        for (int i = 0; i < sides.length; i++) {
            int x = 49 + i * 28;
            box(x - 10, 79, 20, 36, 0x102734);
            if (i >= 4)
                box(x - 9, 80, 18, 34, RED);
            label(sides[i], x, 119, WHITE);
            label(i >= 4 ? "100%" : "0%", x, 69, i >= 4 ? RED : WHITE);
        }
        label(book.tr("opLeak") + "   0%", 119, 136, RED);
        label(book.tr("launchVent") + "   0%", 119, 149, RED);
        label(book.tr("opExample"), 119, 165, GOLD);
    }

    private void ignitionLimit(float time) {
        float progress = ease(time / 135);
        label(book.tr("launchPressure"), 119, 61, WHITE);
        box(40, 94, 158, 41, 0x102734);
        box(40, 99, 158, 1, RED);
        for (int i = 0; i <= Math.round(156 * progress); i++)
            box(40 + i, 130 - i * 31 / 156, 2, 2, BLUE);
        label(String.format(Locale.ROOT, "%.2f / 5.00 MPa", 3 + 2 * progress), 119, 79, progress >= 1 ? RED : BLUE);
        label(book.tr(progress >= 1 ? "launchLimit" : "launchIgnition"), 119, 147, progress >= 1 ? RED : GREEN);
        label(book.tr("opExample"), 119, 165, GOLD);
    }

    public void draw(int step, float time) {
        build.reset();
        switch (step) {
            case 0, 3 -> reactor.draw(ReactorLesson.Step.CUT, 0);
            case 1 -> {
                build.powerLine();
                build.focus(-.45f, .4f, 0);
                build.draw(119, 109, 26, 19, 15);
                label("1 000 000 HE/t", 119, 57, BLUE);
                box(70, 152, 98, 3, 0x446374);
                box(70 + (int) (time % 44 * 2), 152, 10, 3, GOLD);
                label("1 030 × 1 MHE", 119, 164, GOLD);
            }
            case 2 -> wall(true, time);
            case 4 -> controls(step);
            case 5 -> wall(false, time);
            case 6 -> {
                if (completing())
                    wall(false, time);
                else
                    controls(step);
            }
            case 8 -> restartSettings();
            case 9 -> ignitionLimit(time);
            case 7 -> {
                reactor.draw(ReactorLesson.Step.START, time);
                if (time >= 130) {
                    box(89, 162, 60, 15, 0x10302d);
                    label(book.tr("modeONLINE"), 119, 166, GREEN);
                }
            }
        }
    }

    public void overlay(int step, float time) {
        if (step == 0) {
            for (int i = 0; i < 19; i++)
                box(343 - i / 2, 68 + i, 1 + i, 1, 0x952d24);
            box(343, 74, 2, 7, WHITE);
            box(343, 83, 2, 2, WHITE);
            int y = 99;
            for (String line : Minecraft.getMinecraft().fontRenderer
                    .listFormattedStringToWidth("§l" + book.tr("launchWarning"), 182)) {
                book.text(line, 343, y, 0x851e18, 1, true);
                y += 12;
            }
            book.button(book.tr("readShutdown") + "  >", 252, 172, 184, 16, true, () -> book.openLesson("shutdown", 0));
            book.text("§o" + book.tr("launchLiability"), 343, 207, 0x171310, .8f, true);
        } else if (step == 3) {
            for (int i = 0; i < 5; i++) {
                boolean checked = time > i * 14 + 6;
                book.text(checked ? "[x]" : "[ ]", 249, 103 + i * 18, checked ? 0x237048 : 0x815436, 1, false);
                book.fit(book.tr("launchCheck" + i), 269, 103 + i * 18, 166, 0x302921);
            }
            book.button(book.tr("launchRisks") + "  >", 252, 200, 184, 16, true, () -> book.openLesson("launch", 8));
        } else if (step == 8) {
            book.button(book.tr("launchReturn"), 252, 200, 184, 16, true, () -> book.openLesson("launch", 3));
        } else if (step == 9) {
            book.button(book.tr("launchPilot") + "  >", 252, 200, 184, 16, true, () -> book.openLesson("stability", 6));
        } else if (step != 7)
            super.overlay(step, time);
    }
}
