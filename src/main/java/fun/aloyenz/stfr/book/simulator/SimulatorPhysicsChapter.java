package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.util.function.DoubleToIntFunction;

import fun.aloyenz.stfr.reactor.simulation.PhysicsExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

final class SimulatorPhysicsChapter {

    private final SimulatorScreen screen;

    SimulatorPhysicsChapter(SimulatorScreen screen) {
        this.screen = screen;
    }

    private PhysicsLesson fusion, rotation;
    PhysicsLesson lesson() {
        if (screen.panel.screen == 4) {
            if (fusion == null)
                fusion = new PhysicsLesson(false, screen.panel.fusionPage);
            return fusion;
        }
        if (rotation == null)
            rotation = new PhysicsLesson(true, screen.panel.spinPage);
        return rotation;
    }

    void turnPhysics(int delta) {
        var lab = lesson();
        lab.changePage(lab.page + delta);
        if (lab.spin)
            screen.panel.spinPage = lab.page;
        else
            screen.panel.fusionPage = lab.page;
    }

    void draw() {
        PhysicsLesson lab = lesson();
        var spread = lab.spread(screen.ru);
        screen.mid("§l" + (lab.spin
                ? screen.tr("Вращение ядра", "Core rotation")
                : screen.tr("Термоядерная реакция", "Fusion reaction")), 23, 21, 192, INK);
        screen.box(23, 35, 192, 1, LINE);
        screen.label("0" + (lab.page + 1) + "   /   " + spread.title(), 25, 42, 188, GOLD);
        screen.lines(spread.intro(), 25, 58, 188, 4, INK);
        screen.formula(spread.equation(), 99);
        screen.lines(spread.notation(), 25, 139, 188, 4, DIM);
        screen.lines(spread.task(), 25, 182, 188, 4, CYAN);
        screen.button("<", 23, 229, 24, false, () -> turnPhysics(-1));
        screen.mid((lab.page + 1) + " / 4", 49, 231, 46, INK);
        screen.button(">", 97, 229, 24, false, () -> turnPhysics(1));
        screen.button(screen.tr("Оглавление", "Contents"), 124, 229, 91, false, () -> screen.panel.screen = 1);
        String sample = lab.spin ? screen.tr("Разгон с нуля", "From rest") : (lab.source == 0 ? "D–D" : "D–T");
        screen.mid(lab.source == 2
                ? screen.tr("Снимок", "Snapshot") + "   /   " + num(lab.data.tick / 20D) + " s"
                : sample, 248, 21, 192, CYAN);
        screen.box(248, 35, 192, 1, LINE);
        if (lab.spin)
            screen.button(screen.tr("Пример", "Example"), 248, 41, 85, lab.source == 0,
                    () -> lab.load(PhysicsExperiment.example(false), 0));
        else {
            screen.button("D–D", 248, 41, 41, lab.source == 0, () -> lab.load(PhysicsExperiment.example(false), 0));
            screen.button("D–T", 292, 41, 41, lab.source == 1, () -> lab.load(PhysicsExperiment.example(true), 1));
        }
        screen.button(screen.tr("Снимок ядра", "Core snapshot"), 336, 41, 104, lab.source == 2, () -> {
            var sampleData = screen.sim.state.physicsSnapshot();
            if (sampleData.empty())
                screen.message(screen.tr("Сначала запустите реактор", "Start the reactor first"));
            else
                lab.load(sampleData, 2);
        });
        String horizontal, vertical, control, readout;
        if (lab.spin) {
            horizontal = switch (lab.page) {
                case 1 -> "Pc (kPa)";
                case 2 -> "t (s)";
                default -> "b";
            };
            vertical = switch (lab.page) {
                case 0 -> "A";
                case 1 -> "L";
                default -> "RPM";
            };
            control = switch (lab.page) {
                case 0 -> screen.tr("Секции", "Sections") + "  m = " + lab.workers;
                case 1 -> "|v| = " + num(lab.speed) + " RPM";
                case 2 -> screen.tr("Смещение", "Offset") + "  b = " + lab.drive;
                default -> screen.tr("Давление корпуса", "Case pressure") + "  Pc = " + num(lab.pressure) + " kPa";
            };
            readout = switch (lab.page) {
                case 0 -> "Δv = " + num(lab.current() / 1000) + " RPM/t";
                case 1 -> "Δ|v| = " + num((Math.abs(
                        lab.speed * 1000 + PhysicsExperiment.change(lab.speed * 1000, lab.pressure, 0, lab.workers))
                        - lab.speed * 1000) / 1000) + " RPM/t";
                case 2 -> "v₀ = " + num(lab.data.rotation / 1000) + " RPM   Pc = " + num(lab.pressure) + " kPa";
                default -> "v* = " + num(lab.equilibrium()) + " RPM";
            };
        } else {
            horizontal = lab.page == 1 ? "S (%)" : "θ";
            vertical = switch (lab.page) {
                case 2 -> "D + T (μ/t)";
                case 3 -> "Q (U/t)";
                default -> "R (/t)";
            };
            control = lab.page == 1
                    ? "θ = " + num(lab.theta)
                    : screen.tr("Подавление", "Suppression") + "  S = " + lab.suppression + "%";
            var burn = lab.burn();
            readout = switch (lab.page) {
                case 0 -> "T = " + num(lab.theta * StfrCoreSimulation.CORE_TEMP_NOMINAL) + " kC";
                case 1 -> "m = " + lab.workers + "     f = " + num(burn.control());
                case 2 -> "D  " + num(burn.deuterium()) + "     T  " + num(burn.tritium()) + " μ/t";
                default -> screen.tr("В ядро до отбора", "Core before extraction") + "   " + num(burn.heat()) + " U/t";
            };
        }
        screen.mid(vertical + "   " + num(lab.current()), 295, 61, 98, CYAN);
        physicsGraph(lab);
        screen.label(num(lab.min()), 248, 145, 40, DIM);
        screen.mid(horizontal + " = " + num(lab.x()), 286, 145, 111, INK);
        screen.mid(num(lab.max()), 398, 145, 42, DIM);
        screen.mid(readout, 248, 160, 192, GOLD);
        screen.mid(control, 248, 181, 192, INK);
        int marker = 254 + (int) Math.round(180 * lab.control());
        screen.box(254, 197, 180, 3, LINE);
        screen.box(254, 197, marker - 254, 3, CYAN);
        screen.box(marker - 2, 194, 4, 9, INK);
        screen.hit(248, 191, 192, 15, () -> {
            screen.input.startDrag(() -> lab.setControl((screen.mx - 254) / 180D));
        });
        screen.mid(screen.tr("Тяните точку графика или ползунок", "Drag the point or the slider"), 248, 211, 192, DIM);
        screen.button(screen.tr("К пульту", "Station"), 248, 229, 89, false, () -> screen.go(screen.panel.page));
        screen.button(screen.sim.paused ? screen.tr("Продолжить", "Resume") : screen.tr("Пауза", "Pause"), 340, 229,
                100, !screen.sim.paused, screen::toggle);
    }

    private void physicsGraph(PhysicsLesson lab) {
        double[] plot = lab.samples();
        double selected = lab.current();
        double low = Math.min(0, selected), high = Math.max(0, selected);
        for (double n : plot) {
            low = Math.min(low, n);
            high = Math.max(high, n);
        }
        // Leave headroom for peaks between the sampled temperatures.
        high = high > 0 ? high * 1.05 : 0;
        low = low < 0 ? low * 1.05 : 0;
        if (high == low)
            high = 1;
        final double bottom = low, range = high - low;
        DoubleToIntFunction y = v -> 137 - (int) Math.round(61 * (v - bottom) / range);
        screen.box(248, 72, 192, 70, DARK);
        for (int i = 0; i < 7; i++)
            screen.box(254 + i * 30, 76, 1, 62, LINE);
        for (int i = 0; i < 5; i++)
            screen.box(254, 76 + i * 15, 181, 1, LINE);
        if (low < 0)
            screen.box(254, y.applyAsInt(0), 181, 1, DIM);
        int prev = y.applyAsInt(plot[0]);
        for (int i = 0; i < plot.length; i++) {
            int v = y.applyAsInt(plot[i]);
            screen.box(254 + i, Math.min(prev, v), 1, Math.abs(prev - v) + 1, CYAN);
            prev = v;
        }
        int x = 254 + (int) Math.round(180 * (lab.x() - lab.min()) / (lab.max() - lab.min()));
        screen.box(x, 76, 1, 62, GOLD);
        screen.box(x - 2, Math.max(76, Math.min(137, y.applyAsInt(selected))) - 2, 5, 5, GOLD);
        screen.mid("↑ " + num(high), 248, 61, 43, DIM);
        screen.mid("↓ " + num(low), 397, 61, 43, DIM);
        if (screen.over(248, 72, 192, 70)) {
            int i = Math.max(0, Math.min(180, screen.mx - 254));
            screen.tip = num(lab.min() + (lab.max() - lab.min()) * i / 180) + "    →    " + num(plot[i]);
        }
        screen.hit(248, 72, 192, 70, () -> {
            screen.input.startDrag(() -> lab.select(lab.min() + (lab.max() - lab.min()) * (screen.mx - 254) / 180D));
        });
    }
}
