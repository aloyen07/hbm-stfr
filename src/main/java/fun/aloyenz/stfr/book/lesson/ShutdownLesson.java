package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.LOGIC_BREAKER;
import static fun.aloyenz.stfr.item.STFRItems.FUEL_CAPSULE;

import java.util.Locale;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundEvent;

import fun.aloyenz.stfr.sound.STFRSounds;

final class ShutdownLesson extends PanelLesson {

    private final ReactorIllustration reactor;
    private static final EnumFacing[] SIDES = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST,
            EnumFacing.UP, EnumFacing.DOWN};
    private final ItemStack capsule = new ItemStack(FUEL_CAPSULE, 1, 1);
    private int tick, pressed = -100, automatic;
    private boolean key = true;
    private ISound effect;

    ShutdownLesson(BookScreen book, ReactorIllustration reactor) {
        super(book, 7);
        this.reactor = reactor;
        stage(1, monitor, rx, modifier);
        stage(2, tx, new ItemStack(Blocks.LEVER), new ItemStack(Blocks.STONE_BUTTON));
        stage(4, new ItemStack(LOGIC_BREAKER));
    }

    public void leaving(int step, int direction) {
        tick = automatic = 0;
        pressed = -100;
        key = true;
    }

    public void stop() {
        if (effect != null)
            Minecraft.getMinecraft().getSoundHandler().stopSound(effect);
        effect = null;
    }

    private void play(SoundEvent event, float pitch) {
        stop();
        effect = PositionedSoundRecord.getRecord(event, pitch, .28f);
        Minecraft.getMinecraft().getSoundHandler().playSound(effect);
    }

    private void lever() {
        key = !key;
        play(SoundEvents.BLOCK_LEVER_CLICK, key ? .6f : .5f);
    }

    private void pulse() {
        if (key || pressed >= 0)
            return;
        pressed = tick;
        play(SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, .6f);
    }

    private void cancel() {
        book.openLesson("shutdown", 2);
        play(SoundEvents.BLOCK_LEVER_CLICK, .6f);
    }

    public boolean click(int step, int x, int y) {
        if (step != 2 && step != 3)
            return false;
        if (x >= 64 && x <= 108 && y >= 54 && y <= 104) {
            if (step == 3)
                cancel();
            else if (pressed < 0)
                lever();
            return true;
        }
        if (x >= 45 && x <= 78 && y >= 105 && y <= 145) {
            if (step == 2)
                pulse();
            return true;
        }
        return false;
    }

    public void tick(int step, int elapsed) {
        tick++;
        if (step == 2 && book.isAutoplay()) {
            automatic++;
            if (automatic == 18 && key)
                lever();
            if (automatic == 50) {
                if (key)
                    lever();
                pulse();
            }
        }
        if (tick - pressed == 8)
            play(SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF, .5f);
        if (step == 4 && elapsed == 65)
            play(STFRSounds.BREAKER_SWITCH, 1);
        if (step == 4 && elapsed == 84)
            play(STFRSounds.REACTOR_SHUTDOWN, 1);
        if (step == 5 && elapsed == 4)
            play(STFRSounds.VACUUM, 1);
        if (step == 6 && elapsed == 12)
            play(SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, .8f);
    }

    private void check(float time) {
        if (time < 30) {
            reactor.shutdown(0, time, null);
            box(89, 162, 60, 15, 0x10302d);
            label(book.tr("modeONLINE"), 119, 166, GREEN);
            return;
        }
        time -= 30;
        int index = (int) (time / 21) % 6;
        reactor.shutdown(0, time, SIDES[index]);
        for (int i = 0; i < 6; i++) {
            int x = 46 + i * 29;
            boolean done = time >= (i + 1) * 21;
            box(x - 12, 162, 24, 17, i == index ? 0x825027 : 0x102c3d);
            label(SIDES[i].getName().substring(0, 1).toUpperCase(Locale.ROOT), x - 5, 167, WHITE);
            if (i < 4)
                book.sprite(capsule, x + 5, 170, 12, 0, false);
            box(x - 12, 178, 24, 2, done ? GREEN : i == index ? GOLD : 0x49697c);
        }
        label(Math.min(6, (int) (time / 21)) + " / 6", 183, 45, time >= 126 ? GREEN : GOLD);
    }

    private void gauge(int y, String title, int value, int target, boolean rising) {
        boolean ok = rising ? value >= target : value <= target;
        int color = ok ? GREEN : RED;
        box(43, y, 152, 46, 0x091f2a);
        box(45, y + 2, 148, 42, 0x143445);
        book.fit(book.tr(title), 52, y + 8, 89, WHITE);
        label(value + "%", 167, y + 8, color);
        box(52, y + 26, 134, 8, 0x081b22);
        box(52, y + 26, 134 * value / 100, 8, color);
        box(52, y + 26, 134 * value / 100, 2, ok ? 0xb1ffe1 : 0xffb293);
        box(52 + 134 * target / 100, y + 23, 1, 14, GOLD);
    }

    private void panel(int step) {
        boolean on = step == 2 && key;
        build.operatorPanel(on, tick - pressed < 8);
        label(on ? "KEY ON" : "KEY OFF", 86, 56, on ? GREEN : GOLD);
        label("SSTB", 58, 147, pressed >= 0 ? GREEN : GOLD);
        label(step == 3 || pressed >= 0 ? book.tr("modeSHUTDOWN") : book.tr("modeONLINE"), 119, 166,
                step == 3 || pressed >= 0 ? GOLD : GREEN);
    }

    private void disconnect(float time) {
        if (time < 45) {
            reactor.shutdown(430 + time * .7f, time, null);
        } else if (time < 84) {
            build.breakerPanel(time < 65 ? 0x7fff : 0);
            build.draw(119, 111, 32, 0, 0);
            label(time < 65 ? "15 / 15" : "0 / 15", 119, 166, GOLD);
        } else {
            reactor.shutdown(470 + time - 84, time, null);
            box(75, 162, 88, 15, 0x102c3d);
            label(book.tr("coreOff"), 119, 166, BLUE);
        }
    }

    private void collect(float time) {
        reactor.shutdown(810, time, null);
        for (int i = 0; i < 48; i++) {
            double p = (time + i * 2) % 96 / 96;
            if (time >= 96 + i)
                continue;
            double a = i * 2.4 + p * 3;
            double r = 34 * (1 - p);
            int x = (int) (119 + Math.cos(a) * r), y = (int) (111 + Math.sin(a) * r);
            box(x, y, 2, 2, i % 3 == 0 ? WHITE : BLUE);
        }
        box(58, 166, 122, 5, 0x102c3d);
        box(59, 167, Math.min(120, (int) (time * 120 / 144)), 3, BLUE);
    }

    public void draw(int step, float time) {
        build.reset();
        switch (step) {
            case 0 -> check(time);
            case 1 -> {
                int stress = 42 - Math.round(24 * ease((time - 10) / 70));
                int shield = 48 + Math.round(24 * ease((time - 45) / 80));
                gauge(60, "stopShield", shield, 60, true);
                gauge(114, "stopStress", stress, 20, false);
                if (stress <= 20 && shield >= 60)
                    label(book.tr("canStop"), 119, 168, GREEN);
            }
            case 2, 3 -> panel(step);
            case 4 -> disconnect(time);
            case 5 -> collect(time);
            case 6 -> {
                reactor.drawLocking(Math.max(-1, 38 - (int) time));
                label(time < 40 ? book.tr("unlocking") : book.tr("modeOFFLINE"), 119, 166, time < 40 ? BLUE : GREEN);
            }
        }
    }

    public void overlay(int step, float time) {
        switch (step) {
            case 0 -> {
                int y = 134;
                for (String line : Minecraft.getMinecraft().fontRenderer
                        .listFormattedStringToWidth("§l" + book.tr("stopWarning"), 182)) {
                    book.text(line, 248, y, 0x851e18, 1, false);
                    y += 12;
                }
            }
            case 1, 2, 4 -> super.overlay(step, time);
            case 3 -> {
                float cooled = ease(time / 110);
                box(252, 131, 184, 34, 0x143445);
                book.fit(book.tr(time < 48 ? "stabilizing" : "coolingPhase"), 260, 137, 164, WHITE);
                for (int i = 0; i < 22; i++)
                    box(260 + i * 8, 151, 6, 7, i < 22 - 19 * cooled ? (i < 5 ? BLUE : i < 15 ? GOLD : RED) : 0x294e5e);
                book.button(book.tr("cancelStop"), 252, 176, 184, 16, true, this::cancel);
            }
            case 6 -> book.button(book.tr("backLaunch"), 252, 176, 184, 16, true, () -> book.openLesson("launch", 0));
        }
    }
}
