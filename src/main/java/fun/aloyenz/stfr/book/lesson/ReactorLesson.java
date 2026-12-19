package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.book.lesson.ReactorLesson.Step.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.MathHelper;

import fun.aloyenz.stfr.sound.STFRSounds;

final class ReactorLesson implements BookScreen.Lesson {

    enum Step {

        CUT,
        START,
        FEED,
        REGIONS,
        MIX,
        TEMPERATURE,
        PRESSURE,
        FIELD,
        STRESS,
        ROTOR,
        STABILIZER,
        SPIN,
        SPEED,
        INPUT,
        OFFSET,
        SUPPRESS,
        LASER,
        PERMEATE,
        VENT,
        TRANSFER,
        PRODUCTS,
        GAS,
        HEAT,
        BALANCE
    }

    enum Chapter {

        inside(CUT, START, FEED, REGIONS),
        plasma(MIX, TEMPERATURE, PRESSURE, FIELD, STRESS),
        rotors(ROTOR, STABILIZER, SPIN, SPEED),
        regulation(INPUT, OFFSET, SUPPRESS, LASER, PERMEATE, VENT),
        casing(TRANSFER, PRODUCTS, GAS, HEAT, BALANCE);

        final Step[] steps;
        Chapter(Step... steps) {
            this.steps = steps;
        }
    }

    private static final int GREEN = 0x80edaf, YELLOW = 0xffce61, RED = 0xff746b, BLUE = 0x8bdfff;
    private final Chapter chapter;
    private final BookScreen book;
    private final ReactorIllustration scene;
    private final List<ISound> sounds = new ArrayList<>();
    private boolean humming;

    ReactorLesson(BookScreen book, Chapter chapter, ReactorIllustration scene) {
        this.book = book;
        this.chapter = chapter;
        this.scene = scene;
    }

    public int stages() {
        return chapter.steps.length;
    }

    public int duration(int stage) {
        return switch (chapter.steps[stage]) {
            case CUT, START, ROTOR, STABILIZER -> BookScreen.Lesson.super.duration(stage);
            default -> ReactorIllustration.PERIOD;
        };
    }

    public void tick(int stage, int elapsed) {
        Step step = chapter.steps[stage];
        if (step == CUT || Minecraft.getMinecraft().player == null)
            return;
        if (step == START) {
            if (elapsed == 1)
                play(STFRSounds.MOTOR_RAMPUP, .11f, 1.35f, false);
            if (elapsed == 24)
                play(STFRSounds.STARTUP_CORE, .075f, 1.6f, false);
            if (elapsed == 112)
                play(STFRSounds.BEACON_ACTIVATE, .13f, 1.1f, false);
            if (elapsed < 118)
                return;
        }
        if (!humming) {
            play(STFRSounds.HUMMING, .035f, 1, true);
            humming = true;
        }
    }

    private void play(SoundEvent event, float volume, float pitch, boolean loop) {
        ISound sound = new PositionedSoundRecord(event.getSoundName(), SoundCategory.BLOCKS, volume, pitch, loop, 0,
                ISound.AttenuationType.NONE, 0, 0, 0);
        sounds.add(sound);
        Minecraft.getMinecraft().getSoundHandler().playSound(sound);
    }

    public void stop() {
        for (ISound sound : sounds)
            Minecraft.getMinecraft().getSoundHandler().stopSound(sound);
        sounds.clear();
        humming = false;
    }

    public void draw(int stage, float time) {
        scene.draw(chapter.steps[stage], time);
    }

    private int row;
    private void reading(String key, String value, int color) {
        int y = 165 + row++ * 17;
        book.fit(book.tr("meter_" + key), 256, y, 91, 0xbad4dd);
        book.text(value, 435 - Minecraft.getMinecraft().fontRenderer.getStringWidth(value), y, color, 1, false);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%,d", Math.round(value)).replace(',', ' ');
    }

    private void meter(String key, double value, String unit, int color) {
        reading(key, number(value) + unit, color);
    }

    private void stress(double load) {
        meter("load", load, "%", load >= 100 ? RED : load >= 85 ? YELLOW : GREEN);
    }

    private void speed(double rpm) {
        meter("spin", rpm, " RPM", Math.abs(rpm) >= 150000 || Math.abs(rpm) <= 81000 ? YELLOW : GREEN);
    }

    private void pressure(double p) {
        meter("pressure", p, " kPa", p <= 1000000 ? RED : p >= 5000000 ? YELLOW : GREEN);
    }

    public void overlay(int stage, float time) {
        Step step = chapter.steps[stage];
        annotations(step, time);
        Gui.drawRect(248, 144, 440, 218, 0xff796f54);
        Gui.drawRect(249, 145, 439, 217, 0xff112833);
        book.text(book.tr("meter_title"), 256, 150, BLUE, .86f, false);
        Gui.drawRect(255, 160, 433, 161, 0xff385564);
        row = 0;
        double p = ReactorIllustration.change(time);
        double pulse = Math.sin(time * .065);
        switch (step) {
            case CUT -> {
                meter("slice", scene.layers(), "", BLUE);
                meter("units", 6, "", GREEN);
            }
            case START -> {
                reading("phase", book.tr(
                        time < 24 ? "motorPhase" : time < 63 ? "fieldPhase" : time < 112 ? "feedPhase" : "burnPhase"),
                        BLUE);
                meter("field", 100 * MathHelper.clamp((time - 24) / 32, 0, 1), "%", BLUE);
                meter("input", 35 * MathHelper.clamp((time - 63) / 40, 0, 1), "%", GREEN);
            }
            case FEED, INPUT -> {
                meter("input", 15 + 40 * p, "%", BLUE);
                pressure(2100000 + 1100000 * p);
            }
            case REGIONS, TRANSFER -> {
                meter("temp", 31505000 + 5000 * pulse, " kC", BLUE);
                meter("wall", 620 + 180 * p, " °C", GREEN);
            }
            case MIX, PRODUCTS -> {
                meter("fuel", 80 - 25 * p, "%", BLUE);
                meter("products", 20 + 25 * p, "%", YELLOW);
            }
            case TEMPERATURE -> {
                meter("temp", 24000000 + 15000000 * p, " kC", BLUE);
                double relative = ReactorIllustration.relativePower(p);
                meter("peak", relative, "%", relative < 80 ? YELLOW : GREEN);
            }
            case PRESSURE -> pressureSweep(p);
            case FIELD -> {
                double strength = 100 - 75 * p;
                meter("field", strength, "%", strength <= 25 ? RED : strength <= 75 ? YELLOW : GREEN);
                reading("marks", "75 / 50 / 25 %", YELLOW);
            }
            case STRESS -> {
                int load = ReactorIllustration.shieldLoad(p);
                stress(load);
                meter("field", ReactorIllustration.shieldStrength(time), "%", load >= 100 ? YELLOW : GREEN);
                reading("marks", "85 / 100 %", YELLOW);
            }
            case ROTOR -> {
                meter("rotor", 200 * .001 * 20 * 60 / (2 * Math.PI), " RPM", BLUE);
                speed(110000);
            }
            case STABILIZER -> {
                meter("units", 6, "", GREEN);
                meter("field", 100, "%", GREEN);
                speed(110000);
            }
            case SPIN, SPEED -> {
                double rpm = step == SPIN ? 60000 + 60000 * p : 120000 + 52000 * p;
                speed(rpm);
                pressure(EXAMPLE_PRESSURE);
                double spin = Math.floor(rpm / 4000) + Math.max(0, Math.floor(rpm / 200) - 800);
                stress(Math.max(0, Math.floor(EXAMPLE_PRESSURE / 60000) - Math.floor(rpm / 2500)) + spin);
            }
            case OFFSET -> {
                meter("offset", 20 - 40 * p, "", BLUE);
                speed(110000 - 220000 * p);
            }
            case SUPPRESS -> {
                meter("rf", 60 * p, "%", BLUE);
                meter("rate", 100 - 60 * p, "%", GREEN);
            }
            case LASER -> {
                meter("laser", 45 * p, "%", BLUE);
                meter("temp", 25000000 + 6500000 * p, " kC", GREEN);
                meter("charge", 90 - 35 * p, "%", YELLOW);
            }
            case PERMEATE, VENT -> {
                meter(step == VENT ? "vent" : "leak", 50 * p, "%", BLUE);
                meter("gas", step == VENT ? 73000 - 36000 * p : 35000 + 26000 * p, " kPa",
                        step == VENT && p < .09 ? YELLOW : GREEN);
            }
            case GAS -> {
                double gas = 52000 + 28000 * p;
                meter("gas", gas, " kPa", gas >= 80000 ? RED : gas >= 70000 ? YELLOW : GREEN);
                reading("marks", "70 000 / 80 000", YELLOW);
            }
            case HEAT -> {
                double heat = 750 + 260 * p;
                meter("wall", heat, " °C", heat >= 1010 ? RED : heat >= 950 ? YELLOW : GREEN);
                reading("marks", "950 / 1 010 °C", YELLOW);
            }
            case BALANCE -> {
                meter("heatIn", 90, " MW", BLUE);
                meter("heatOut", 60 + 30 * p, " MW", p < 1 ? YELLOW : GREEN);
                meter("net", 30 * (1 - p), " MW", p < 1 ? YELLOW : GREEN);
            }
        }
    }

    private void callout(String key, int x, int y, int endX, int endY, int color) {
        String label = book.tr("tag_" + key);
        int half = Minecraft.getMinecraft().fontRenderer.getStringWidth(label) / 2 + 4;
        int left = MathHelper.clamp(x - half, 27, 211 - 2 * half);
        int ink = 0xff000000 | color;
        Gui.drawRect(Math.min(x, endX), y, Math.max(x, endX) + 1, y + 1, ink);
        Gui.drawRect(endX, Math.min(y, endY), endX + 1, Math.max(y, endY), ink);
        Gui.drawRect(endX - 1, endY - 1, endX + 2, endY + 2, ink);
        Gui.drawRect(left, y - 6, left + 2 * half, y + 7, 0xf0091a26);
        book.text(label, left + half, y - 4, color, 1, true);
    }

    private void annotations(Step step, float time) {
        switch (step) {
            case FEED, INPUT -> callout("capsule", 81, 65, scene.capsuleX(), scene.capsuleTop(), YELLOW);
            case REGIONS -> {
                callout("core", 71, 71, 115, 108, BLUE);
                callout("case", 154, 158, scene.caseX(), 111, YELLOW);
            }
            case ROTOR -> {
                if (time > 62)
                    callout("rotor", 76, 61, 119, 100, YELLOW);
            }
            case FIELD, STRESS -> callout("field", 172, 67, scene.shieldX(), 111, BLUE);
            case TEMPERATURE -> {
                Gui.drawRect(45, 153, 193, 181, 0xed10232f);
                for (int i = 0; i <= 140; i++) {
                    int y = curveY(i / 140.);
                    Gui.drawRect(49 + i, y, 50 + i, y + 2, 0xff75ddff);
                }
                double p = ReactorIllustration.change(time);
                int x = 49 + (int) (140 * p), y = curveY(p);
                Gui.drawRect(x - 2, y - 2, x + 3, y + 3, 0xffffcf64);
            }
            case PERMEATE -> callout("case", 164, 63, 158, 90, YELLOW);
            case VENT -> callout("out", 147, 55, 178, 53, YELLOW);
            case TRANSFER, HEAT -> callout("wall", 147, 61, scene.caseX(), 111, RED);
            default -> {
            }
        }
    }

    private int curveY(double p) {
        return 177 - (int) ((ReactorIllustration.relativePower(p) - 64) * .56);
    }

    private static final double EXAMPLE_PRESSURE = 3000000;

    private void pressureSweep(double p) {
        double value = 800000 + 4400000 * p;
        pressure(value);
        reading("low", "1 000 000", RED);
        reading("high", "5 000 000", YELLOW);
    }
}
