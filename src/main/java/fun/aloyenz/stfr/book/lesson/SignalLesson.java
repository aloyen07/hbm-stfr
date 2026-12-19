package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundEvent;

final class SignalLesson extends PanelLesson {

    private final ItemStack lever = new ItemStack(Blocks.LEVER), button = new ItemStack(Blocks.STONE_BUTTON),
            lamp = new ItemStack(Blocks.REDSTONE_LAMP);

    SignalLesson(BookScreen book) {
        super(book, 7);
        stage(0, frame, cable, tx, rx);
        stage(1, tx, lever, button);
        stage(2, tx, modifier);
        targets(2, new Hit(26, 79, 81), new Hit(85, 50, 112));
        stage(3, tx, lever, button);
        stage(4, tx, modifier);
        targets(4, new Hit(26, 79, 81));
        stage(5, lever, tx, rx, monitor);
        stage(6, rx, new ItemStack(Items.REDSTONE), lamp, modifier);
        targets(6, new Hit(26, 78, 111));
    }

    private static boolean leverOn(int step, int tick) {
        return step == 3 && tick % 80 < 52 || step == 5 && tick % 140 < 100;
    }

    private static boolean buttonDown(int tick) {
        int phase = tick % 80;
        return phase >= 30 && phase < 38;
    }

    @Override
    public void tick(int step, int elapsed) {
        super.tick(step, elapsed);
        boolean powered = leverOn(step, elapsed);
        if (powered != leverOn(step, elapsed - 1))
            click(SoundEvents.BLOCK_LEVER_CLICK, powered ? .6f : .5f);
        if (step == 3 && buttonDown(elapsed) != buttonDown(elapsed - 1)) {
            boolean pressed = buttonDown(elapsed);
            click(pressed ? SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON : SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF,
                    pressed ? .6f : .5f);
        }
    }

    private void click(SoundEvent sound, float pitch) {
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getRecord(sound, pitch, .3f));
    }

    private void panel(String title, String first, String second, boolean selected, boolean repeat) {
        box(105, 64, 101, 88, 0x101e28);
        book.fit(title, 110, 71, 91, GOLD);
        box(110, 86, 91, 16, selected ? 0x285345 : 0x384a57);
        book.fit((selected ? "[x] " : "[ ] ") + first, 113, 90, 84, selected ? GREEN : WHITE);
        box(110, 106, 91, 16, 0x384a57);
        book.fit(second, 113, 110, 84, WHITE);
        book.fit(repeat ? book.tr("interval") : I18n.format("gui.done"), 113, 132, 86, BLUE);
    }

    private void groups(boolean fuel, float time) {
        String control = I18n.format("gui.hbmstfr.signal.group.control");
        String input = I18n.format("gui.hbmstfr.signal.group.fuel");
        panel(book.tr("topFace"), fuel ? input : control, fuel ? control : input, time >= 14, false);
    }

    private void output(boolean on) {
        for (int x = 0; x <= 4; x++)
            build.place(x, -1, 0, Blocks.STONE);
        build.place(0, 0, 0, LOGIC_RECEIVER);
        for (int x = 1; x < 4; x++)
            build.dust(x, on ? 16 - x : 0);
        build.place(4, 0, 0, on ? Blocks.LIT_REDSTONE_LAMP : Blocks.REDSTONE_LAMP);
        build.focus(2, -.45f, 0);
        build.draw(119, 106, 31, 23, 14);
        label(on ? "15" : "0", 103, 78, on ? GOLD : WHITE);
        label(I18n.format("signal.hbmstfr.secondary_heater_active") + "  " + (on ? "ON" : "OFF"), 117, 162, GOLD);
    }

    public void draw(int step, float time) {
        build.reset();
        if (step == 0) {
            build.place(0, 0, 0, MAINFRAME);
            for (int x = 1; x <= 2; x++) {
                if (time >= x * 5)
                    build.place(-x, 0, 0, DATA_CABLE);
                if (time >= 16 + x * 5)
                    build.place(x, 0, 0, DATA_CABLE);
            }
            if (time >= 14)
                build.place(-3, 0, 0, LOGIC_TRANSMITTER);
            if (time >= 30)
                build.place(3, 0, 0, LOGIC_RECEIVER);
            build.draw(119, 112, 23, 22, 14);
            label(book.tr("count1"), 55, 145, WHITE);
            label(book.tr("count2"), 182, 145, WHITE);
            label("Mainframe", 119, 74, GOLD);
            return;
        }
        if (step == 6) {
            boolean on = time >= 55 && time % 100 >= 50;
            if (time < 55) {
                build.place(0, 0, 0, LOGIC_RECEIVER);
                build.draw(64, 111, 40, 25, -35);
                panel(book.tr("count2"), I18n.format("signal.hbmstfr.secondary_heater_active"),
                        I18n.format("signal.hbmstfr.secondary_drain_active"), time >= 26, false);
            } else {
                output(on);
            }
            return;
        }
        if (step == 5) {
            int phase = (int) time % 140;
            boolean held = leverOn(step, (int) time);
            build.controls(true, held, false, false);
            for (int x = 1; x < 4; x++)
                build.place(x, 0, 0, DATA_CABLE);
            build.place(4, 0, 0, LOGIC_RECEIVER);
            build.focus(2, 0, 0);
            build.draw(119, 121, 29, 15, 8);
            box(144, 71, 63, 32, 0x0b171d);
            label("$FUEL", 175, 76, BLUE);
            label((30 + Math.min(5, phase / 20 + 1)) + "%", 175, 89, GREEN);
            if (held)
                box(80 + phase % 20 * 4, 118, 6, 6, RED);
            label(held ? "ON   /   20 t" : "OFF", 118, 153, GOLD);
            return;
        }
        boolean active = leverOn(step, (int) time);
        boolean mounted = step == 1 || step == 3;
        boolean pressed = step == 3 && buttonDown((int) time);
        build.controls(mounted, active, mounted, pressed);
        if (mounted) {
            if (step == 3) {
                build.place(1, 0, 0, DATA_CABLE);
                build.place(2, 0, 0, DATA_CABLE);
                build.place(3, 0, 0, MAINFRAME);
            }
            build.draw(86, 119, step == 3 ? 36 : 49, 25, 36);
        } else
            build.draw(69, 111, 42, 26, 36);
        if (step == 1 || step == 3) {
            label("KEY", 84, 57, active ? BLUE : GOLD);
            label("SSTB", 52, 150, pressed ? BLUE : GOLD);
        } else if (time < 26) {
            groups(step == 4, time);
        } else if (step == 2) {
            boolean side = time >= 70;
            String key = I18n.format("signal.hbmstfr.key");
            panel(book.tr(side ? "sideFace" : "topFace"), side ? "SSTB" : key, side ? key : "SSTB",
                    time >= (side ? 85 : 26), false);
            if (time >= 26)
                label(key, 74, 70, GREEN);
            if (time >= 85)
                label("SSTB", 54, 149, GREEN);
        } else {
            panel(book.tr("topFace"), I18n.format("signal.hbmstfr.fuel_flow_up"),
                    (time >= 50 ? "[x] " : "[ ] ") + book.tr("repeat"), time >= 26, true);
        }
    }
}
