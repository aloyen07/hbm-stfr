package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;

import fun.aloyenz.stfr.sound.STFRSounds;

final class IncidentLesson extends OperationLesson {

    // Illustrative traces, in the displayed units. No world or reactor state is changed.
    record Trace(int initial, int fault, int result, int scale, String unit) {

        int at(float t) {
            return Math
                    .round(initial + (fault - initial) * ease((t - 26) / 58) + (result - fault) * ease((t - 112) / 68));
        }
    }
    static final Trace[] TRACES = {new Trace(820, 1020, 840, 1100, " °C"), new Trace(98, 57, 93, 100, "%"),
            new Trace(6, 5, 6, 6, " / 6"), new Trace(100, 0, 100, 100, "%"), new Trace(0, 0, 100, 100, "%"),
            new Trace(6, 2, 5, 6, " / 6"), new Trace(0, 0, 4, 4, " / 4"), new Trace(95, 46, 0, 100, "%")};
    private static final int DAMAGE = 7;
    IncidentLesson(BookScreen book, ReactorIllustration reactor) {
        super(book, TRACES.length, reactor);
    }

    public boolean replayFromStart() {
        return true;
    }

    public void tick(int step, int elapsed) {
        if (elapsed == 72)
            beep();
        if (elapsed == 91 && (step >= 4 || step == 1))
            Minecraft.getMinecraft().getSoundHandler()
                    .playSound(PositionedSoundRecord.getRecord(STFRSounds.ALARM_BEEP_2, 1, .2f));
    }

    private int phase(float time) {
        return time < 48 ? 0 : time < 112 ? 1 : time < 181 ? 2 : 3;
    }

    public void draw(int step, float time) {
        Trace trace = TRACES[step];
        int value = trace.at(time), phase = phase(time);
        boolean lost = step == DAMAGE && phase == 3;
        int color = phase == 0 ? BLUE : phase == 1 || step == DAMAGE ? RED : phase == 2 ? GOLD : GREEN;
        box(34, 56, 170, 96, 0x102936);
        book.fit(book.tr("incidentMeter" + step), 40, 62, 111, WHITE);
        book.fit(lost ? "---" : value + trace.unit, 155, 62, 46, color);
        // Six sections around the core. Only the last example drops telemetry.
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            int x = 77 + (int) Math.round(26 * Math.cos(a)), y = 111 + (int) Math.round(26 * Math.sin(a));
            if (step == DAMAGE && time >= 130 + i * 9) {
                float drift = ease((time - 130 - i * 9) / 12);
                int dx = (int) (10 * drift * Math.cos(a)), dy = (int) (10 * drift * Math.sin(a));
                box(x - 5 + dx, y - 4 + dy, 5, 4, 0x815047);
                box(x + 2, y + 2, 4, 3, 0x55616a);
                box(x + dx + 3, y + dy - 5, 2, 2, RED);
                continue;
            }
            boolean offline = (step == 2 || step == 5) && i >= value;
            int ink = offline ? RED : step == 6 && i < value ? BLUE : lost ? RED : 0x6090a0;
            box(x - 6, y - 6, 13, 13, ink);
            box(x - 5, y - 5, 11, 11, 0x203f50);
            box(x - 2, y - 2, 5, 5, ink);
        }
        if (!lost)
            for (int j = -13; j <= 13; j++) {
                int w = (int) Math.sqrt(169 - j * j);
                box(77 - w, 111 + j, w * 2 + 1, 1, color);
                if (w > 3 && Math.abs(j) < 11)
                    box(79 - w, 111 + j, w * 2 - 3, 1, 0x183444);
            }
        for (int j = 0; j <= 4; j++)
            box(119, 81 + j * 15, 78, 1, 0x294654);
        for (int i = 0; i < 77; i++) {
            float t = i * 3;
            if (t > time || step == DAMAGE && t >= 181)
                break;
            int a = trace.at(t) * 59 / trace.scale, b = trace.at(t + 3) * 59 / trace.scale;
            box(119 + i, 140 - Math.max(a, b), 2, Math.abs(a - b) + 2,
                    t < 48 ? BLUE : t < 112 || step == DAMAGE ? RED : t < 181 ? GOLD : GREEN);
        }
        box(34, 159, 170, 19, 0x0b202b);
        book.fit(book.tr("incidentPhase" + step + "_" + phase), 40, 164, 158, color);
    }

    public void overlay(int step, float time) {
        box(248, 151, 192, 68, 0x112833);
        for (int i = 1; i <= 3; i++) {
            int y = 144 + i * 20;
            int ink = i == 1 || step == DAMAGE ? RED : i == 2 ? GOLD : GREEN;
            if (i == phase(time))
                box(251, y - 5, 186, 18, 0x284957);
            box(256, y + 1, 5, 5, ink);
            book.fit(book.tr("incidentPhase" + step + "_" + i), 266, y, 168, WHITE);
        }
    }
}
