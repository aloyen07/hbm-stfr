package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.reactor.experiment.ShieldLoad;

final class SimulatorShieldChapter {

    private final SimulatorScreen screen;

    SimulatorShieldChapter(SimulatorScreen screen) {
        this.screen = screen;
    }

    ContainmentLesson containment;
    private boolean pointEdited;
    void turnShield(int delta) {
        int previous = screen.panel.shieldPage;
        screen.panel.shieldPage = Math.floorMod(previous + delta, 5);
        boolean mapAndForecast = previous >= 3 && screen.panel.shieldPage >= 3;
        if (!mapAndForecast && !pointEdited && containment.tick < 0)
            containment.example(screen.panel.shieldPage);
        else
            containment.fit(screen.panel.shieldPage);
    }

    void draw() {
        int page = screen.panel.shieldPage;
        if (containment == null)
            containment = new ContainmentLesson(page);
        var lab = containment;
        var spread = lab.text(page, screen.ru);
        screen.mid(screen.tr("§lУдержание плазмы", "§lPlasma confinement"), 23, 21, 192, INK);
        screen.box(23, 35, 192, 1, LINE);
        screen.label("0" + (page + 1) + "   /   " + spread.title(), 25, 42, 188, GOLD);
        screen.lines(spread.intro(), 25, 58, 188, 4, INK);
        screen.formula(spread.equation(), 99);
        screen.lines(spread.notation(), 25, 136, 188, 4, DIM);
        screen.lines(spread.task(), 25, 181, 188, 4, CYAN);
        screen.button("<", 23, 229, 24, false, () -> turnShield(-1));
        screen.mid((page + 1) + " / 5", 49, 231, 46, INK);
        screen.button(">", 97, 229, 24, false, () -> turnShield(1));
        screen.button(screen.tr("Оглавление", "Contents"), 124, 229, 91, false, () -> screen.panel.screen = 1);
        String source = lab.tick < 0
                ? screen.tr("Пример", "Example")
                : screen.tr("Снимок  ", "Snapshot  ") + num(lab.tick / 20D) + " s";
        screen.mid((pointEdited ? "* " : "") + source, 248, 21, 192, CYAN);
        screen.box(248, 35, 192, 1, LINE);
        boolean overloadExample = page == 4 && lab.load().total() < 100;
        screen.button(overloadExample ? screen.tr("Перегрузка", "Overload") : screen.tr("Пример", "Example"), 248, 40,
                76, lab.tick < 0, () -> {
                    pointEdited = false;
                    lab.example(page == 4 && !overloadExample ? 3 : page);
                });
        screen.button(screen.tr("Снимок ядра", "Core snapshot"), 327, 40, 113, lab.tick >= 0, () -> {
            if (screen.values.get("CORE") == 0) {
                screen.message(screen.tr("Сначала запустите реактор", "Start the reactor first"));
                return;
            }
            lab.snapshot(screen.sim.state, page);
            pointEdited = false;
        });
        if (page == 4)
            shieldForecast(lab);
        else
            stabilityMap(lab);
        screen.button(screen.tr("К пульту", "Station"), 248, 229, 89, false, () -> screen.go(screen.panel.page));
        screen.button(screen.sim.paused ? screen.tr("Продолжить", "Resume") : screen.tr("Пауза", "Pause"), 340, 229,
                100, !screen.sim.paused, screen::toggle);
    }

    private void stabilityMap(ContainmentLesson lab) {
        int x = 277, y = 67, w = ContainmentLesson.WIDTH, h = ContainmentLesson.HEIGHT;
        // Emit one quad per horizontal band instead of a draw call per cell.
        GlStateManager.disableTexture2D();
        var tess = Tessellator.getInstance();
        var buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w;) {
                int end = i + 1, c = lab.color(i, j);
                while (end < w && lab.color(end, j) == c)
                    end++;
                int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                buf.pos(x + i, y + j + 1, 0).color(r, g, b, 255).endVertex();
                buf.pos(x + end, y + j + 1, 0).color(r, g, b, 255).endVertex();
                buf.pos(x + end, y + j, 0).color(r, g, b, 255).endVertex();
                buf.pos(x + i, y + j, 0).color(r, g, b, 255).endVertex();
                i = end;
            }
        }
        tess.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        for (int i = 1; i < 4; i++) {
            screen.box(x + i * w / 4, y, 1, h, 0x337dbad6);
            screen.box(x, y + i * h / 4, w, 1, 0x337dbad6);
        }
        int px = x + lab.x(), py = y + lab.y();
        screen.box(px, y, 1, h, 0x99ffffff);
        screen.box(x, py, w, 1, 0x99ffffff);
        screen.box(px - 3, py - 3, 7, 7, DARK);
        screen.box(px - 2, py - 2, 5, 5, INK);
        screen.box(px - 1, py - 1, 3, 3, GOLD);
        screen.label("P / 10⁶", 248, 56, 36, DIM);
        for (int i = 0; i <= 2; i++) {
            int j = i * (h - 1) / 2;
            screen.mid(num(lab.pressureAt(j) / 1e6), 248, y + j - 4, 26, DIM);
        }
        screen.label("0", x, 148, 20, DIM);
        screen.mid("|v|  RPM", x + 30, 148, 88, DIM);
        screen.mid(num(lab.speedAt(w - 1)), x + w - 39, 148, 39, DIM);
        if (screen.over(x, y, w, h)) {
            double v = lab.speedAt(screen.mx - x), p = lab.pressureAt(screen.my - y);
            screen.tip = Math.round(v) + " RPM    P " + Math.round(p) + "    S " + num(ShieldLoad.at(v, p).total())
                    + "%";
        }
        screen.hit(x, y, w, h, () -> {
            screen.input.startDrag(() -> {
                lab.select(screen.mx - x, screen.my - y);
                pointEdited = true;
            });
        });
        ShieldLoad load = lab.load();
        screen.mid("MSSR " + num(load.mssr()) + "    S = " + num(load.total()) + "%", 285, 56, 153,
                load.total() >= 100 ? RED : load.total() >= 85 ? GOLD : CYAN);
        screen.button(Math.round(lab.rpm) + " RPM", 248, 160, 92, false,
                () -> screen.number("RPM", Math.round(lab.rpm), 1000000, v -> {
                    lab.rpm = v;
                    lab.fit(screen.panel.shieldPage);
                    pointEdited = true;
                }));
        screen.button("P " + Math.round(lab.pressure), 343, 160, 97, false,
                () -> screen.number("P", Math.round(lab.pressure), 1000000000, v -> {
                    lab.pressure = v;
                    lab.fit(screen.panel.shieldPage);
                    pointEdited = true;
                }));
        String[] names = screen.words("Давление|Жёсткость|Вращение", "Pressure|Rigidity|Spin");
        double[] amounts = {load.pressure(), load.rigidity(), load.spin()};
        for (int i = 0; i < 3; i++) {
            int a = 248 + 65 * i;
            screen.mid(names[i], a, 178, 62, i == screen.panel.shieldPage ? CYAN : DIM);
            screen.mid(num(amounts[i]) + "%", a, 189, 62, INK);
        }
        String[] ranges = {"0–20", "21–84", "85–99", "100+"};
        for (int i = 0; i < 4; i++) {
            screen.box(248 + 48 * i, 204, 47, 14, ContainmentLesson.PALETTE[i]);
            screen.mid(ranges[i], 249 + 48 * i, 207, 45, INK);
            if (ContainmentLesson.band(load.total()) == i)
                screen.box(248 + 48 * i, 219, 47, 1, GOLD);
        }
    }

    private void shieldForecast(ContainmentLesson lab) {
        double[] points = lab.forecast();
        double load = lab.load().total();
        screen.mid("S = " + num(load) + "%     H = " + num(points[0]) + "%", 248, 59, 192, load >= 100 ? RED : INK);
        screen.box(248, 72, 192, 64, DARK);
        for (int i = 0; i <= 5; i++)
            screen.box(278 + i * 30, 75, 1, 57, LINE);
        for (int level : new int[]{100, 60, 0}) {
            int y = 131 - (int) Math.round(level * .56);
            screen.box(278, y, 151, 1, level == 60 ? 0xff996938 : LINE);
            screen.mid(level + "%", 249, y - 4, 27, DIM);
        }
        int last = -1;
        for (int i = 0; i < points.length; i++) {
            int y = 131 - (int) Math.round(points[i] * .56);
            if (last < 0)
                last = y;
            screen.box(278 + i, Math.min(last, y), 2, Math.abs(last - y) + 1, points[i] < 60 ? RED : CYAN);
            last = y;
            if (points[i] < 1)
                break;
        }
        if (screen.over(278, 72, 151, 64)) {
            int i = screen.mx - 278;
            screen.tip = num(i * .4) + " s   /   " + num(points[i]) + "%";
        }
        String result = points[150] < 1
                ? screen.tr("Потеря щита", "Shield loss")
                : "60 s    H = " + num(points[150]) + "%";
        screen.mid(result, 248, 140, 192, points[150] < 60 ? RED : INK);
        screen.mid(screen.tr("Электроды", "Electrodes") + "   " + Math.round(lab.coverage * 100) + "%", 248, 155, 192,
                DIM);
        screen.box(254, 170, 180, 3, LINE);
        int span = (int) Math.round(lab.coverage * 180);
        screen.box(254, 170, span, 3, CYAN);
        screen.box(254 + span - 2, 167, 4, 9, INK);
        screen.hit(248, 164, 192, 15, () -> {
            screen.input.startDrag(() -> {
                lab.coverage = Math.max(0, Math.min(100, Math.round((screen.mx - 254) / 1.8))) / 100D;
                pointEdited = true;
            });
        });
        screen.button("H " + num(lab.shield) + "%", 248, 184, 87, false,
                () -> screen.number("H %", Math.round(lab.shield), 100, v -> {
                    lab.shield = v;
                    pointEdited = true;
                }));
        screen.button(screen.tr("Секции ", "Sections ") + lab.working, 338, 184, 102, false,
                () -> screen.number("m", lab.working, 6, v -> {
                    lab.working = (int) v;
                    pointEdited = true;
                }));
        screen.button(screen.tr("Изменить нагрузку на карте", "Edit stress on the map"), 248, 206, 192, false,
                () -> turnShield(-1));
    }
}
