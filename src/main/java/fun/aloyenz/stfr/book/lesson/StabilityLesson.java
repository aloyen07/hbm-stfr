package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import fun.aloyenz.stfr.client.render.monitor.StfrMonitorGraphics;
import fun.aloyenz.stfr.sound.StfrSceneSounds;

final class StabilityLesson extends OperationLesson {

    private final DisplayLesson displays;
    private final NBTTagCompound panicData = new NBTTagCompound();
    private int stopTick, replayStart;
    private boolean manualControl;
    private static final int SHUTDOWN_TICK = 180;

    StabilityLesson(BookScreen book, ReactorIllustration reactor, DisplayLesson displays) {
        super(book, 14, reactor);
        this.displays = displays;
        panicData.setString("state", "ONLINE");
        panicData.setBoolean("exists", true);
        panicData.setDouble("shield", 64);
        for (int i = 0; i < 6; i++)
            panicData.setString("section" + i, "READY");
        stage(0, frame, rx, monitor);
        stage(1, monitor, modifier, presets);
        stage(2, monitor, tx);
        stage(3, frame, cable, new ItemStack(STFR_ALARM));
        stage(5, new ItemStack(AUTOPILOT_1), new ItemStack(AUTOPILOT_2), new ItemStack(AUTOPILOT_3));
        stage(6, frame, cable, new ItemStack(AUTOPILOT_3), new ItemStack(Blocks.LEVER));
        stage(7, new ItemStack(AUTOPILOT_3), monitor);
    }

    public void leaving(int step, int direction) {
        super.leaving(step, direction);
        stopTick = replayStart = 0;
        manualControl = false;
    }

    public void tick(int step, int elapsed) {
        if (step == 12 && elapsed <= duration(step) && (elapsed - 1) % 23 == 0)
            Minecraft.getMinecraft().getSoundHandler()
                    .playSound(PositionedSoundRecord.getRecord(StfrSceneSounds.get("alarms.beep3"), 1, .22f));
        if ((step == 2 && (elapsed == 74 || elapsed == 103)) || (step == 3 && elapsed == 30)
                || (step == 8 && elapsed == 86))
            beep();
    }

    private void dashboard(float time) {
        bar("stopShield", 62, 96, GREEN, "96%");
        bar("stopStress", 86, 27, GOLD, "27%");
        bar("opCase", 110, 82, BLUE, (820 + Math.round(3 * Math.sin(time / 15))) + " °C");
        bar("opSpin", 134, 60, BLUE, "92 000 rpm");
        status(false, "opNormal");
    }

    private void drift(float time) {
        float p = ease(time / 130);
        int d = 91 - Math.round(38 * p), temp = 820 + Math.round(214 * p);
        bar("opD", 60, d, BLUE, d + "%");
        bar("opHe", 85, 100 - d, GOLD, (100 - d) + "%");
        bar("opCase", 110, temp / 11, temp >= 1010 ? RED : temp >= 950 ? GOLD : GREEN, temp + " °C");
        for (int i = 0; i < 149; i++) {
            int y = 150 - Math.round(16 * ease((time - 149 + i) / 130));
            box(45 + i, y, 2, 2, y < 137 ? RED : y < 141 ? GOLD : BLUE);
        }
        status(temp >= 950, temp >= 1010 ? "opCritical" : temp >= 950 ? "opHot" : "opNormal");
    }

    private void adjust(float time) {
        example(90, 35, 35);
        demonstrate(0, 50, time);
        demonstrate(1, 50, time);
        int pressure = OperationModel.pressure(settings[0], settings[1]);
        int rpm = 72000 + settings[2] * 1000;
        boolean pressureBad = pressure >= 5000 || pressure <= 1000, spinBad = rpm <= 81000 || rpm >= 150000;
        bar("meter_pressure", 65, pressure / 70, pressureBad ? RED : BLUE, pressure + "000 kPa");
        bar("opSpin", 98, rpm / 1800, spinBad ? RED : GREEN, rpm + " rpm");
        bar("opCaseGas", 131, settings[1], settings[1] >= 85 ? GOLD : BLUE, (20 + settings[1] / 2) + "000 kPa");
        status(pressureBad || spinBad, pressureBad ? "opPressure" : spinBad ? "opSpeed" : "opNormal");
    }

    private void compare(float time) {
        label(book.tr("opTarget"), 119, 58, WHITE);
        for (int i = 0; i < 3; i++) {
            int y = 81 + i * 32;
            label("III".substring(0, i + 1), 47, y, GOLD);
            label(i == 0 ? "PID" : "PID + MPC", 92, y, WHITE);
            label(i == 0 ? "—" : (i == 1 ? "2 " : "15 ") + book.tr("pilotSeconds"), 176, y, BLUE);
            box(61, y + 13, 135, 3, 0x102734);
            if (i > 0)
                box(61, y + 13, Math.round((i == 1 ? 18 : 135) * ease(time / 65)), 3, BLUE);
        }
    }

    private void mixture(float time) {
        boolean changed = time >= 36;
        float ramp = ease((time - 55) / 95);
        label(changed ? "4 × D  +  AM" : "BF  +  SB", 119, 60, GOLD);
        for (int i = 0; i < 5; i++) {
            int x = 53 + i * 33;
            int value = changed ? (i == 4 ? (time >= 55 ? 1 : 0) : Math.round(52 * ramp)) : (i == 4 ? 0 : 52);
            box(x - 10, 94, 20, 50, 0x102734);
            int height = (value + 1) / 2;
            if (height > 0)
                box(x - 10, 144 - height, 20, height, i == 4 ? GOLD : BLUE);
            label(value + "%", x, 79, WHITE);
            label(changed ? (i == 4 ? "AM" : "D") : (i < 2 ? "BF" : i < 4 ? "SB" : "—"), x, 148, WHITE);
        }
        label(book.tr(changed && time < 55 ? "pilotClosed" : "opExample"), 119, 168, GOLD);
    }

    private void panic(float time) {
        int tick = (int) time;
        box(27, 68, 184, 76, 0x0b1a23);
        box(28, 69, 182, 74, 0x647683);
        box(30, 71, 178, 70, 0x263945);
        box(31, 72, 176, 68, 0x07151d);
        box(104, 144, 30, 8, 0x263945);
        box(89, 152, 60, 3, 0x647683);
        box(194, 140, 7, 2, tick % 40 < 20 ? RED : GREEN);
        panicData.setInteger("ticks", tick);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(31, 73, 0);
            GlStateManager.scale(.8f, .8f, 1);
            StfrMonitorGraphics.previewPanic(Minecraft.getMinecraft().fontRenderer, panicData, tick);
        } finally {
            GlStateManager.popMatrix();
        }
        label(book.tr("opExample"), 119, 166, GOLD);
    }

    private void stopExample(float time) {
        if (!manualControl)
            stopTick = Math.min(SHUTDOWN_TICK, Math.max(0, (int) time - replayStart));
        boolean locked = stopTick >= SHUTDOWN_TICK;
        int stress = 58 - 38 * stopTick / SHUTDOWN_TICK;
        label(book.tr(manualControl ? "pilotResources" : locked ? "modeSHUTDOWN" : "pilotPrepare"), 119, 62,
                manualControl ? GREEN : locked ? RED : GOLD);
        bar("opFuelLeft", 86, 60, GOLD, "6000 mB");
        bar("stopStress", 119, stress, locked ? GREEN : GOLD, stress + "%");
        box(70, 131, 1, 8, WHITE);
        status(locked, manualControl ? "opExample" : locked ? "pilotLocked" : "pilotCancel");
    }

    public void draw(int step, float time) {
        build.reset();
        switch (step) {
            case 0 -> {
                if (time < 48)
                    reactor.shutdown(0, time, null);
                else
                    displays.operatorRack(time - 48);
            }
            case 1 -> dashboard(time);
            case 2 -> drift(time);
            case 3 -> {
                build.networkDevice(STFR_ALARM, false, time);
                label("Mainframe", 58, 144, WHITE);
                label(book.tr("opAlarm"), 177, 144, GOLD);
                if (time >= 24) {
                    float phase = (time - 24) % 36;
                    box(70 + (int) (phase * 2.5), 99 - (int) (phase * .15f), 5, 4, GOLD);
                    for (int i = 0; i < 3; i++)
                        box(168 + i * 10, 66 - i * 3, 3, 6 + (int) (phase % 8), RED);
                }
            }
            case 4 -> adjust(time);
            case 5 -> compare(time);
            case 6 -> {
                build.networkDevice(AUTOPILOT_3, time > 42, time);
                label("Mainframe", 58, 145, WHITE);
                label("III   " + (time > 42 ? "ON" : "OFF"), 177, 145, time > 42 ? GREEN : GOLD);
            }
            case 7 -> {
                int fuel = 9000 - Math.round(3000 * ease(time / 132));
                bar("opFuelLeft", 62, fuel / 100, BLUE, fuel + " mB");
                bar("opLimit", 96, 60, GOLD, "6000 mB");
                int stress = 38 - Math.round(20 * ease((time - 132) / 60));
                bar("stopStress", 130, stress, stress > 20 ? GOLD : GREEN, stress + "%");
                label(fuel > 6000
                        ? book.tr("modeONLINE")
                        : stress > 20 ? book.tr("stabilizing") : book.tr("modeSHUTDOWN"), 119, 166, GREEN);
            }
            case 8 -> {
                int water = 800 - 600 * Math.round(100 * ease(time / 115)) / 100;
                bar("opWater", 63, water / 10, water <= 200 ? RED : BLUE, water + " 000 mB");
                bar("opLimit", 96, 20, GOLD, "200 000 mB");
                int temp = 830 + Math.round(ease(time / 115) * 120);
                bar("opCase", 129, temp / 11, temp >= 950 ? RED : BLUE, temp + " °C");
                status(water <= 200, water <= 200 ? "pilotPrepare" : "opHot");
            }
            case 9 -> {
                int feed = time < 40 ? 52 : Math.round(30 * ease((time - 100) / 80));
                label(book.tr(time < 40 ? "modeONLINE" : "pilotNew"), 119, 68, WHITE);
                bar("pilotFeed", 105, feed, feed == 0 ? GOLD : BLUE, feed + "%");
                status(false, feed == 0 ? "pilotClosed" : "opExample");
            }
            case 10 -> mixture(time);
            case 11 -> {
                int fuel = 40 - Math.round(40 * ease(time / 180));
                int reserve = Math.round(58 * ease((time - 24) / 110));
                bar("pilotReserve", 66, fuel * 100 / 40, GOLD, fuel + " mB");
                bar("opD", 112, reserve, BLUE, reserve + "%");
                status(false, "opExample");
            }
            case 12 -> panic(time);
            case 13 -> stopExample(time);
        }
    }

    public void overlay(int step, float time) {
        if (step == 4)
            sliders("opInput", "opLeak", "opOffset");
        else if (step == 8)
            note("opCaution", 150, 0x851e18);
        else if (step >= 9 && step <= 11)
            book.button(book.tr("refuel") + "  >", 252, 200, 184, 16, true, () -> book.openLesson("refuel", 0));
        else if (step == 13) {
            boolean replay = manualControl || stopTick >= SHUTDOWN_TICK;
            book.button(book.tr(replay ? "pilotReplay" : "pilotManual"), 252, 137, 184, 16, true, () -> {
                if (replay) {
                    replayStart = (int) time;
                    stopTick = 0;
                    manualControl = false;
                } else if (stopTick < SHUTDOWN_TICK)
                    manualControl = true;
            });
            note("pilotOption", 165, 0x754226);
        } else if (step == 12)
            book.button(book.tr("readShutdown") + "  >", 252, 200, 184, 16, true, () -> book.openLesson("shutdown", 0));
        else
            super.overlay(step, time);
    }
}
