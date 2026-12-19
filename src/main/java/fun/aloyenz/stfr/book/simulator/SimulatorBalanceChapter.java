package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.util.function.DoubleToIntFunction;
import java.util.function.IntConsumer;
import java.util.function.IntToDoubleFunction;

import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

final class SimulatorBalanceChapter {

    private final SimulatorScreen screen;

    SimulatorBalanceChapter(SimulatorScreen screen) {
        this.screen = screen;
    }

    private BalanceLesson thermalLab, energyLab;
    BalanceLesson balanceLab() {
        if (screen.panel.screen == 7) {
            if (thermalLab == null)
                thermalLab = new BalanceLesson(false, screen.panel.thermalPage, screen.sim.state.balance(true));
            return thermalLab;
        }
        if (energyLab == null)
            energyLab = new BalanceLesson(true, screen.panel.energyPage, screen.sim.state.balance(true));
        return energyLab;
    }

    void turnBalance(int delta) {
        var lab = balanceLab();
        lab.turn(lab.index() + delta);
        if (lab.energy)
            screen.panel.energyPage = lab.index();
        else
            screen.panel.thermalPage = lab.index();
    }

    void draw() {
        var lab = balanceLab();
        var page = lab.text(screen.ru);
        var data = lab.data;
        screen.mid("§l" + (lab.energy
                ? screen.tr("Энергетический баланс", "Energy balance")
                : screen.tr("Тепловой баланс", "Thermal balance")), 23, 21, 192, INK);
        screen.box(23, 35, 192, 1, LINE);
        screen.label("0" + (lab.index() + 1) + "   /   " + page.name(), 25, 42, 188, GOLD);
        screen.lines(page.intro(), 25, 56, 188, 4, INK);
        screen.formula(page.equation(), 97);
        screen.lines(page.note(), 25, 134, 188, 4, DIM);
        screen.lines(page.task(), 25, 179, 188, 4, CYAN);
        screen.button("<", 23, 229, 24, false, () -> turnBalance(-1));
        screen.mid((lab.index() + 1) + " / " + lab.count(), 49, 231, 46, INK);
        screen.button(">", 97, 229, 24, false, () -> turnBalance(1));
        screen.button(screen.tr("Оглавление", "Contents"), 124, 229, 91, false, () -> screen.panel.screen = 1);

        screen.mid(
                data.tick < 0
                        ? screen.tr("Пример   /   D–D", "Example   /   D–D")
                        : screen.tr("Снимок   /   ", "Snapshot   /   ") + num(data.tick / 20D) + " s",
                248, 21, 192, CYAN);
        screen.box(248, 35, 192, 1, LINE);
        screen.button(screen.tr("Пример", "Example"), 248, 40, 78, data.tick < 0,
                () -> lab.load(screen.sim.state.balance(true), lab.index()));
        screen.button(screen.tr("Снимок ядра", "Core snapshot"), 329, 40, 111, data.tick >= 0, () -> {
            if (screen.values.get("CORE") == 0) {
                screen.message(screen.tr("Сначала запустите реактор", "Start the reactor first"));
                return;
            }
            lab.load(screen.sim.state.balance(false), lab.index());
        });
        var points = lab.samples();
        var p = lab.current();
        String axis = switch (lab.page) {
            case 0 -> "RPM";
            case 1 -> "t (s)";
            case 2, 4 -> "T (°C)";
            case 3, 8 -> "f (%)";
            case 5 -> screen.tr("Секции", "Sections");
            case 6 -> "θ";
            default -> "c (%)";
        };
        String output = switch (lab.page) {
            case 0 -> "HTR";
            case 1 -> "T (°C)";
            case 2 -> screen.tr("Вода mB/t", "Water mB/t");
            case 3 -> "O₂";
            case 4, 5 -> "O";
            case 6 -> "Q (U/t)";
            case 7 -> "G (HE/t)";
            case 8 -> "W (HE/t)";
            default -> "P (HE/t)";
        };
        String reference = switch (lab.page) {
            case 1 -> "T₀";
            case 4, 5 -> "I";
            case 6 -> "A";
            case 8 -> screen.tr("Обогрев", "Heating");
            case 9 -> screen.tr("Баланс", "Break-even");
            default -> "";
        };
        screen.label(output + "  " + num(p.first()), 250, 59, 105, CYAN);
        if (!reference.isEmpty())
            screen.mid(reference + "  " + num(p.second()), 357, 59, 81, GOLD);
        balanceGraph(lab, points);
        screen.label("0", 250, 139, 26, DIM);
        screen.mid(axis + " = " + num(lab.x), 278, 139, 121, INK);
        screen.mid(num(lab.max()), 399, 139, 40, DIM);
        String result = switch (lab.page) {
            case 0 -> "ΔT = +" + num(p.a()) + " °C/t";
            case 1 -> "O = " + num(p.a()) + "     ΔT = " + num(p.b()) + " °C/t";
            case 2 -> screen.tr("Пар  ", "Steam  ") + num(p.a()) + " mB/t    O₁ = " + num(p.b());
            case 3 -> "V = " + num(p.a()) + " mB/t    O₁ = " + num(p.b());
            case 4 -> Double.isNaN(lab.crossing)
                    ? screen.tr("До 1 000 °C отвода не хватает", "Insufficient cooling through 1,000 °C")
                    : "T* = " + num(lab.crossing) + " °C    I − O = " + num(p.a());
            case 5 -> screen.tr("Запас  ", "Margin  ") + "M = " + num(p.first() - p.second());
            case 6 -> screen.tr("Ядро ", "Core ") + num(p.a()) + screen.tr("   Корпус ", "   Casing ") + num(p.b());
            case 7 -> data.direct
                    ? "G (100%) = " + num(p.a()) + " HE/t"
                    : screen.tr("Прямая генерация отключена", "Direct generation disabled");
            case 8 -> screen.tr("Насос  ", "Pump  ") + num(p.a()) + " HE/t";
            default -> "G = " + num(p.a()) + "     " + screen.tr("КПД ", "Net η ") + num(p.b()) + "%";
        };
        screen.mid(result, 249, 152, 190,
                lab.page == 5 && p.first() < p.second() || lab.page == 9 && p.first() < 0 ? RED : INK);
        if (lab.hasFluid()) {
            screen.button("<", 248, 166, 22, false, () -> lab.cycle(-1));
            screen.button(lab.fluid, 273, 166, 142, true, () -> lab.cycle(1));
            screen.button(">", 418, 166, 22, false, () -> lab.cycle(1));
        } else {
            String detail = switch (lab.page) {
                case 0 -> "T = " + num(data.mixture.temperature) + "    Tc = " + num(data.temperature) + " °C";
                case 2 -> data.waterStep() + " mB   →   " + data.steamStep() + " mB";
                case 6 -> screen.tr("Прочие каналы  ", "Other channels  ") + num(p.first() - p.second()) + " U/t";
                default -> "η = " + num(data.efficiency * 100) + "%     k = " + num(data.hePerUnit) + " HE/U";
            };
            screen.mid(detail, 249, 168, 190, DIM);
        }
        if (lab.hasSlider()) {
            String label = switch (lab.page) {
                case 0 -> "Pc (kPa)";
                case 1, 4 -> screen.tr("Приток I", "Input I");
                case 2 -> screen.tr("Отвод пара mB/t", "Steam drain mB/t");
                case 3, 8 -> "T (°C)";
                default -> screen.tr("Циркуляция f (%)", "Flow f (%)");
            };
            screen.mid(label + "   " + num(lab.setting), 248, 187, 192, INK);
            int span = (int) Math.round(180 * lab.setting / lab.limit());
            screen.box(254, 202, 180, 3, LINE);
            screen.box(254, 202, span, 3, CYAN);
            screen.box(252 + span, 199, 4, 9, INK);
            screen.hit(248, 197, 192, 13, () -> {
                screen.input.startDrag(() -> lab.adjust((screen.mx - 254) / 180D));
            });
        } else {
            screen.mid(lab.page == 6
                    ? "T = " + num(lab.x * StfrCoreSimulation.CORE_TEMP_NOMINAL) + " kC"
                    : "Q = " + num(data.gross()) + " U/t", 248, 191, 192, CYAN);
        }
        screen.mid(screen.tr("Тяните точку на графике", "Drag the graph marker"), 248, 213, 192, DIM);
        screen.button(screen.tr("К пульту", "Station"), 248, 229, 89, false, () -> screen.go(screen.panel.page));
        screen.button(screen.sim.paused ? screen.tr("Продолжить", "Resume") : screen.tr("Пауза", "Pause"), 340, 229,
                100, !screen.sim.paused, screen::toggle);
    }

    private void balanceGraph(BalanceLesson lab, BalanceLesson.Point[] points) {
        int crossing = lab.page == 4 && Double.isFinite(lab.crossing)
                ? (int) Math.round(180 * lab.crossing / lab.max())
                : -1;
        plot(points, lab.page != 1, (int) Math.round(180 * lab.x / lab.max()), lab.current().first(), crossing,
                lab.setting, i -> lab.max() * i / 180, i -> lab.select(i / 180D));
    }

    void plot(BalanceLesson.Point[] points, boolean zero, int marker, double value, int crossing, double level,
            IntToDoubleFunction axis, IntConsumer select) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (var p : points) {
            min = Math.min(min, p.first());
            max = Math.max(max, p.first());
            if (Double.isFinite(p.second())) {
                min = Math.min(min, p.second());
                max = Math.max(max, p.second());
            }
        }
        if (zero)
            min = Math.min(0, min);
        final double pad = Math.max(1e-8, (max - min) * .06);
        final double bottom = min - pad, span = max - min + 2 * pad;
        DoubleToIntFunction y = n -> Math.max(73, Math.min(133, 133 - (int) Math.round(60 * (n - bottom) / span)));
        screen.box(248, 70, 192, 66, DARK);
        for (int i = 0; i < 7; i++)
            screen.box(254 + 30 * i, 73, 1, 61, LINE);
        for (int i = 0; i < 5; i++)
            screen.box(254, 73 + 15 * i, 181, 1, LINE);
        for (int line = 0; line < 2; line++) {
            int last = -1;
            for (int i = 0; i < points.length; i++) {
                double n = line == 0 ? points[i].first() : points[i].second();
                if (!Double.isFinite(n))
                    break;
                int v = y.applyAsInt(n);
                if (last < 0)
                    last = v;
                if (line == 0 || i % 5 < 3)
                    screen.box(254 + i, Math.min(last, v), 1, Math.abs(last - v) + 1, line == 0 ? CYAN : GOLD);
                last = v;
            }
        }
        if (crossing >= 0) {
            int tx = 254 + crossing;
            screen.box(tx - 2, y.applyAsInt(level) - 2, 5, 5, GOLD);
        }
        int x = 254 + marker;
        screen.box(x, 73, 1, 61, DIM);
        screen.box(x - 2, y.applyAsInt(value) - 2, 5, 5, INK);
        if (screen.over(248, 70, 192, 66)) {
            int i = Math.max(0, Math.min(180, screen.mx - 254));
            screen.tip = num(axis.applyAsDouble(i)) + "  →  " + num(points[i].first())
                    + (Double.isFinite(points[i].second()) ? "   /   " + num(points[i].second()) : "");
        }
        screen.hit(248, 70, 192, 66, () -> {
            screen.input.startDrag(() -> select.accept(Math.max(0, Math.min(180, screen.mx - 254))));
        });
    }
}
