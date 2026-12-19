package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.util.Arrays;
import java.util.function.DoubleConsumer;

import fun.aloyenz.stfr.book.lesson.Appendices;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

final class SimulatorExperimentChapter {

    private final SimulatorScreen screen;

    SimulatorExperimentChapter(SimulatorScreen screen) {
        this.screen = screen;
    }

    private ExperimentLesson blends, feedback;
    ExperimentLesson experiment() {
        if (screen.panel.screen == 9) {
            if (blends == null)
                blends = new ExperimentLesson(screen.sim.state.balance(true), 0);
            return blends;
        }
        if (feedback == null)
            feedback = new ExperimentLesson(screen.sim.state.balance(true), 5);
        return feedback;
    }

    void turnExperiment(int direction) {
        int start = screen.panel.screen == 9 ? 0 : 5;
        var lab = experiment();
        lab.turn(start + Math.floorMod(lab.page - start + direction, start == 0 ? 5 : 4));
    }

    private void experimentSlider(ExperimentLesson lab, int y, double fraction, DoubleConsumer update) {
        int n = (int) Math.round(180 * fraction);
        screen.box(254, y, 180, 3, LINE);
        screen.box(254, y, n, 3, CYAN);
        screen.box(252 + n, y - 3, 4, 9, INK);
        screen.hit(248, y - 4, 192, 11, () -> {
            screen.input.startDrag(() -> {
                update.accept(Math.max(0, Math.min(1, (screen.mx - 254) / 180D)));
                lab.points = null;
            });
        });
    }

    void draw() {
        var lab = experiment();
        int n = lab.page;
        var page = (screen.ru ? ExperimentLesson.RU : ExperimentLesson.EN)[n];
        int index = n < 5 ? n + 1 : n - 4;
        screen.mid("§l" + (n < 5
                ? screen.tr("Физика топливных смесей", "Fuel mixture physics")
                : screen.tr("Динамическая устойчивость", "Dynamic stability")), 23, 21, 192, INK);
        screen.box(23, 35, 192, 1, LINE);
        screen.label("0" + index + "   /   " + page.name(), 25, 42, 188, GOLD);
        screen.lines(page.intro(), 25, 56, 188, 4, INK);
        screen.formula(page.equation(), 97);
        screen.lines(page.note(), 25, 134, 188, 4, DIM);
        screen.lines(page.task(), 25, 179, 188, 4, CYAN);
        screen.button("<", 23, 229, 24, false, () -> turnExperiment(-1));
        screen.mid(index + " / " + (n < 5 ? 5 : 4), 49, 231, 46, INK);
        screen.button(">", 97, 229, 24, false, () -> turnExperiment(1));
        screen.button(screen.tr("Оглавление", "Contents"), 124, 229, 91, false, () -> screen.panel.screen = 1);
        boolean example = lab.data.tick < 0;
        screen.mid(
                example
                        ? screen.tr("Учебный опыт", "Experiment")
                        : screen.tr("Снимок   /   ", "Snapshot   /   ") + num(lab.data.tick / 20D) + " s",
                248, 21, 192, CYAN);
        screen.box(248, 35, 192, 1, LINE);
        for (int i = 0; i < 2; i++) {
            boolean demo = i == 0;
            screen.button(demo ? screen.tr("Пример", "Example") : screen.tr("Снимок ядра", "Core snapshot"),
                    demo ? 248 : 329, 40, demo ? 78 : 111, demo == example, () -> {
                        if (!demo && screen.values.get("CORE") == 0) {
                            screen.message(screen.tr("Сначала запустите реактор", "Start the reactor first"));
                            return;
                        }
                        var updated = new ExperimentLesson(screen.sim.state.balance(demo), n);
                        if (n < 5)
                            blends = updated;
                        else
                            feedback = updated;
                    });
        }
        lab.calculate();
        var p = lab.points[lab.marker];
        String first = switch (n) {
            case 0, 2 -> "D–T";
            case 1 -> "D–T %";
            case 3 -> "Q U/t";
            case 4 -> lab.metric == 1 ? "A μ/t" : "A U/t";
            case 5 -> "Δe °C/t";
            case 6 -> "+K °C";
            default -> "e °C";
        };
        String second = switch (n) {
            case 0 -> screen.tr("Прямая", "Linear");
            case 1 -> screen.tr("Предел %", "Limit %");
            case 2 -> "D–He³";
            case 3 -> screen.tr("Без He", "No He");
            case 4 -> "B";
            case 6 -> "−K °C";
            case 7 -> "d = 0";
            default -> screen.tr("Цель", "Target");
        };
        screen.label(first + "  " + num(p.first()), 249, 59, 98, CYAN);
        screen.label(second + "  " + num(p.second()), 349, 59, 91, GOLD);
        screen.balance.plot(lab.points, true, lab.marker, p.first(), -1, 0, lab::axis, i -> lab.marker = i);
        String axis = switch (n) {
            case 0 -> screen.tr("Смесь %", "Load %");
            case 1 -> "D %";
            case 2 -> "He³ / (He³ + T) %";
            case 3 -> "He⁴ %";
            case 4 -> "θ";
            case 5 -> "e °C";
            default -> "t (s)";
        };
        screen.label(num(lab.axis(0)), 250, 139, 30, DIM);
        screen.mid(axis + " = " + num(lab.axis(lab.marker)), 279, 139, 130, INK);
        screen.mid(num(lab.axis(180)), 410, 139, 30, DIM);
        if (n == 4)
            blendControls(lab);
        else if (n < 4) {
            screen.mid("N = " + num(lab.mix.total) + " μ", 248, 158, 192, DIM);
            screen.mid("θ = " + num(lab.theta), 248, 179, 192, INK);
            experimentSlider(lab, 196, lab.theta / 2.1, f -> lab.theta = 2.1 * f);
            screen.mid(screen.tr("Тяните точку на графике", "Drag the graph marker"), 248, 212, 192, DIM);
        } else {
            screen.mid(n == 8
                    ? "A = " + num(lab.peak) + " °C"
                    : "T* = " + num(lab.trial.target) + " °C    " + lab.data.coolant, 248, 154, 192, DIM);
            screen.mid("K = " + num(lab.gain), 248, 168, 192, INK);
            experimentSlider(lab, 182, n == 5 ? (lab.gain + 10) / 20 : lab.gain / 10,
                    f -> lab.gain = n == 5 ? 20 * f - 10 : 10 * f);
            if (n >= 7) {
                screen.mid(screen.tr("Задержка  ", "Delay  ") + num(lab.delay / 20D) + " s", 248, 195, 192, INK);
                experimentSlider(lab, 210, lab.delay / 300D, f -> lab.delay = (int) Math.round(f * 300));
            } else
                screen.mid("I = " + num(lab.trial.input) + "    f₀ = " + num(lab.data.flow * 100) + "%", 248, 202, 192,
                        DIM);
        }
        screen.button(screen.tr("К пульту", "Station"), 248, 229, 89, false, () -> screen.go(screen.panel.page));
        screen.button(screen.sim.paused ? screen.tr("Продолжить", "Resume") : screen.tr("Пауза", "Pause"), 340, 229,
                100, !screen.sim.paused, screen::toggle);
    }

    private void blendControls(ExperimentLesson lab) {
        String[] names = {screen.tr("Мощность", "Power"), screen.tr("Расход", "Use"), screen.tr("Тепло", "Heat")};
        for (int i = 0; i < 3; i++) {
            int j = i;
            screen.button(names[i], 248 + i * 65, 151, 62, i == lab.metric, () -> lab.metric = j);
        }
        int side = lab.edit;
        for (int i = 0; i < 2; i++) {
            int j = i;
            screen.button(i == 0 ? "A" : "B", 248, 168 + 18 * i, 26, i == side, () -> lab.edit = j);
        }
        if (side == 1 && lab.original) {
            screen.mid(screen.tr("Состав из снимка", "Snapshot composition"), 277, 176, 163, GOLD);
            screen.button(screen.tr("Заменить смесь B", "Replace mixture B"), 280, 196, 155, false, () -> {
                lab.original = false;
                lab.points = null;
            });
            return;
        }
        int sum = Arrays.stream(lab.weights[side]).sum();
        for (int i = 0; i < 3; i++) {
            int j = i, y = 168 + i * 19;
            String id = lab.ids[side][i];
            var substance = CompositeRegistry.current().substances.get(id);
            screen.button(substance == null ? id : substance.symbol, 278, y, 38, false, () -> {
                if (!lab.fuels.isEmpty())
                    lab.ids[side][j] = lab.fuels.get((lab.fuels.indexOf(id) + 1) % lab.fuels.size());
                lab.points = null;
            });
            if (screen.over(278, y, 38, 13) && substance != null)
                screen.tip = Appendices.name(substance);
            int width = lab.weights[side][i] * 76 / 100;
            screen.box(321, y + 5, 76, 3, LINE);
            screen.box(321, y + 5, width, 3, side == 0 ? CYAN : GOLD);
            screen.box(319 + width, y + 2, 4, 9, INK);
            screen.hit(317, y, 84, 13, () -> {
                screen.input.startDrag(() -> {
                    lab.weights[side][j] = Math.max(0, Math.min(100, (int) Math.round((screen.mx - 321) * 100D / 76)));
                    lab.points = null;
                });
            });
            screen.mid(Math.round(100D * lab.weights[side][i] / Math.max(1, sum)) + "%", 401, y + 3, 39, INK);
        }
    }
}
