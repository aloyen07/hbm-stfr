package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;
import static fun.aloyenz.stfr.book.lesson.CapsuleExchange.Phase;

import java.util.Arrays;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;

import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.sound.STFRSounds;

final class RefuelLesson extends OperationLesson {

    private final FuelScene rig = new FuelScene();
    private final CapsuleExchange exchange = new CapsuleExchange();
    private final ItemStack capsule = new ItemStack(STFRItems.FUEL_CAPSULE);
    private static final int TRITIUM = 0xffbb53;
    private final Blend blend = new Blend();

    RefuelLesson(BookScreen book, ReactorIllustration reactor) {
        super(book, 6, reactor);
        stage(0, monitor, modifier);
        stage(1, capsule, new ItemStack(CAPSULE_FILLER), new ItemStack(FUEL_SLOT));
        stage(3, monitor, new ItemStack(FUEL_SLOT));
        stage(4, capsule, tx, modifier);
    }

    public void leaving(int step, int direction) {
        super.leaving(step, direction);
        exchange.reset();
        blend.reset();
    }

    @Override
    void resetExample() {
        super.resetExample();
        blend.reset();
    }

    private void action() {
        if (exchange.moving())
            return;
        if (exchange.phase == Phase.DONE) {
            exchange.reset();
            return;
        }
        exchange.advance();
        var event = switch (exchange.phase) {
            case RELEASED -> STFRSounds.CLACK_OUT;
            case OUT -> STFRSounds.SLIDE_OUT;
            case IN -> STFRSounds.SLIDE_IN;
            case DONE -> STFRSounds.CLACK_IN;
            default -> throw new IllegalStateException();
        };
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getRecord(event, 1, .4f));
    }

    public boolean click(int step, int x, int y) {
        if (step != 2 || x < 94 || x > 144 || y < 55 || y > 139)
            return false;
        action();
        return true;
    }

    public void tick(int step, int elapsed) {
        if (step == 2) {
            exchange.tick();
            if (book.isAutoplay() && !exchange.moving() && exchange.phase != Phase.DONE && exchange.age >= 24)
                action();
        }
        if (step == 5)
            blend.tick(settings[0], settings[1]);
    }

    private void slot() {
        rig.exchange(exchange.slide(), exchange.phase == Phase.EMPTY, exchange.online());
        box(79, 41, 80, 15, 0x102835);
        label("W    " + (exchange.online() ? "6 / 6" : "5 / 6"), 119, 45, exchange.online() ? GREEN : GOLD);
        status(!exchange.online(), "swap" + exchange.phase.name());
    }

    private void composition(float time) {
        int t = Math.round(40 * ease((time - 15) / 128));
        FuelLesson.ring(119, 105, 44, t, TRITIUM);
        label(t == 0 ? "D-D" : "D-D + D-T", 119, 101, WHITE);
        label("D   " + (100 - t) + "%", 74, 162, BLUE);
        label("T   " + t + "%", 165, 162, TRITIUM);
    }

    private void graph(int y, String name, double[] samples, int color) {
        book.fit(book.tr(name), 115, y, 88, WHITE);
        box(114, y + 12, 88, 29, 0x102835);
        for (int i = 0; i < samples.length; i++) {
            double v = samples[(blend.next + i) % samples.length];
            box(116 + i, y + 38 - (int) (24 * v), 2, 2, color);
        }
    }

    private void controls(float time) {
        example(60, 0, 0);
        demonstrate(1, 40, time);
        int t = (int) Math.round(blend.t * 100);
        FuelLesson.ring(69, 99, 33, t, TRITIUM);
        label("D " + (100 - t) + "%", 69, 89, BLUE);
        label("T " + t + "%", 69, 101, TRITIUM);
        graph(57, "swapPower", blend.power, GOLD);
        graph(106, "opTemp", blend.temp, RED);
        box(35, 160, 168, 18, 0x102835);
        label(book.tr(settings[0] + settings[1] == 0 ? "swapIdle" : "swapTrend"), 119, 165, WHITE);
    }

    public void draw(int step, float time) {
        switch (step) {
            case 0 -> {
                bar("swapWest", 63, Math.max(4, 55 - (int) (time * .4f)), GOLD, "D");
                bar("swapRest", 95, 78, BLUE, "D");
                bar("stopShield", 127, 96, GREEN, "96%");
                status(false, "serviceOnline");
            }
            case 1 -> rig.draw(3, Math.min(time + 18, 140));
            case 2 -> slot();
            case 3 -> {
                reactor.shutdown(0, time, EnumFacing.WEST);
                status(false, "swapBack");
            }
            case 4 -> composition(time);
            case 5 -> controls(time);
        }
    }

    public void overlay(int step, float time) {
        if (step == 2) {
            note("swapWarning", 127, 0x851e18);
            book.button(book.tr("do" + exchange.phase.name()), 250, 179, 186, 18, true, this::action);
            book.fit(book.tr("swapHint"), 251, 206, 185, 0x754226);
        } else if (step == 5)
            sliders("swapD", "swapT");
        else
            super.overlay(step, time);
    }

    /** Illustrative response at fixed cooling. Only the two fuel fractions are shown. */
    static final class Blend {

        final double[] power = new double[84], temp = new double[84];
        int next;
        double t, heat;

        Blend() {
            reset();
        }

        void reset() {
            t = 0;
            heat = .32;
            next = 0;
            Arrays.fill(power, heat);
            Arrays.fill(temp, heat);
        }

        void tick(int d, int tritium) {
            double feed = (d + tritium) / 100d;
            if (feed > 0)
                t += (tritium / (100 * feed) - t) * (1 - Math.exp(-feed / 50));
            double output = Math.min(1, feed * (.53 * (1 - t) * (1 - t) + 2.8 * t * (1 - t)));
            heat += (output - heat) * .045;
            power[next] = output;
            temp[next] = heat;
            next = (next + 1) % power.length;
        }
    }
}
