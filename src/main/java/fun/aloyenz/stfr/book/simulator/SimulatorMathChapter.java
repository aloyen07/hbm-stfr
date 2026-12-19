package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import fun.aloyenz.stfr.book.lesson.Appendices;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.experiment.CoreMath;

final class SimulatorMathChapter {

    private final SimulatorScreen screen;

    SimulatorMathChapter(SimulatorScreen screen) {
        this.screen = screen;
    }

    CoreMath data = CoreMath.example();
    private int component;
    double fraction = .5, heat = 10000;
    private final CoreMath.Point[] curve = new CoreMath.Point[181];
    private double limit;
    private Substance substance() {
        return data.components.get(component);
    }

    private void choose(int index) {
        component = Math.floorMod(index, data.components.size());
        fraction = .5;
        curve[0] = null;
    }

    void capture() {
        CoreMath snapshot = screen.sim.state.mathSnapshot();
        if (snapshot.components.isEmpty()) {
            screen.message(
                    screen.tr("Ядро пусто. Сначала запустите реактор.", "The core is empty. Start the reactor first."));
            return;
        }
        data = snapshot;
        choose(0);
    }

    void turn(int delta) {
        screen.panel.mathPage = Math.floorMod(screen.panel.mathPage + delta, 4);
    }

    void draw() {
        int page = screen.panel.mathPage;
        String[] headings = screen.navigation.mathHeadings();
        screen.mid(screen.tr("§lМатематика ядра", "§lCore mathematics"), 23, 21, 192, INK);
        screen.box(23, 35, 192, 1, LINE);
        screen.label("0" + (page + 1) + "   /   " + headings[page], 25, 42, 188, GOLD);
        switch (page) {
            case 0 -> {
                screen.lines(
                        screen.tr("В капсуле объём измеряют в mB. В ядре количество вещества измеряют в μ.",
                                "Capsules hold a volume in mB. STFR counts the material in the core in units of μ."),
                        25, 58, 188, 4, INK);
                screen.formula("amount", 99);
                screen.lines(
                        screen.tr("V — объём впрыска. Коэффициент k показывает, сколько μ даёт один mB вещества i.",
                                "V is the injected volume. The factor k gives the μ added by one mB of substance i."),
                        25, 141, 188, 4, DIM);
                screen.lines(
                        screen.tr("Удвойте V справа. До начала реакций количество n тоже удвоится.",
                                "Double V on the right. Before reactions, the amount n doubles too."),
                        25, 188, 188, 4, CYAN);
            }
            case 1 -> {
                screen.lines(
                        screen.tr("Сложите количества всех веществ в ядре. В сумму входят и продукты реакции.",
                                "Add up the amounts of all substances in the core, including reaction products."),
                        25, 58, 188, 4, INK);
                screen.formula("share", 99);
                screen.lines(screen.tr(
                        "N — общий запас в μ. Доля x показывает, какая часть смеси приходится на компонент i.",
                        "N is the total in μ. The fraction x is the share of that total made up by substance i."), 25,
                        141, 188, 4, DIM);
                screen.lines(
                        screen.tr(
                                "Добавьте один компонент смеси. Его доля растёт всё медленнее, потому что растёт и N.",
                                "Add one component of a mixture. Its share grows more slowly because N grows too."),
                        25, 188, 188, 4, CYAN);
            }
            case 2 -> {
                screen.lines(
                        screen.tr("Одинаковое количество разных веществ может давить на щит с разной силой.",
                                "Equal amounts of different substances can exert different pressures on the shield."),
                        25, 58, 188, 4, INK);
                screen.formula("pressure", 99);
                screen.lines(screen.tr("Вес w задаёт вклад в плотность ρ. Множитель 10 переводит сумму в шкалу STFR.",
                        "Weight w sets the contribution to density ρ. The factor 10 converts it to STFR units."), 25,
                        141, 188, 4, DIM);
                screen.lines(
                        screen.tr("Внешнее сжатие добавляет Pext. При нулевой добавке давление равно плотности.",
                                "External compression adds Pext. With no extra compression, pressure equals density."),
                        25, 188, 188, 4, CYAN);
            }
            case 3 -> {
                screen.lines(
                        screen.tr(
                                "Каждое вещество вносит вклад c на единицу μ. Для расчёта нагрева C берётся не ниже 1.",
                                "Each substance contributes c per μ. The heating calculation uses a minimum C of 1."),
                        25, 57, 188, 4, INK);
                screen.formula("capacity", 97);
                screen.formula("heat", 134);
                screen.lines(screen.tr(
                        "При неизменном составе добавим тепло Q. Чем больше "
                                + "C, тем меньше вырастет температура T в шкале STFR.",
                        "Add net heat Q at fixed composition. A larger C gives a smaller rise in STFR temperature T."),
                        25, 173, 188, 5, CYAN);
            }
        }
        screen.button("<", 23, 229, 24, false, () -> turn(-1));
        screen.mid((page + 1) + " / 4", 49, 231, 46, INK);
        screen.button(">", 97, 229, 24, false, () -> turn(1));
        screen.button(screen.tr("Оглавление", "Contents"), 124, 229, 91, false, () -> {
            screen.panel.screen = 1;
            screen.offset = 0;
        });
        experiment(page);
    }

    private double ordinate(CoreMath.Point p, int page) {
        return switch (page) {
            case 0 -> p.amount();
            case 1 -> p.share() * 100;
            case 2 -> p.pressure();
            default -> p.temperature() - data.temperature;
        };
    }

    private void experiment(int page) {
        Substance part = substance();
        if (curve[0] == null) {
            limit = data.amount(part) * 2 / part.muPerMb;
            for (int i = 0; i < curve.length; i++)
                curve[i] = data.calculate(part, limit * i / 180, heat);
        }
        String source = data.tick < 0
                ? screen.tr("Пример   /   D + He4", "Example   /   D + He4")
                : screen.tr("Снимок   /   ", "Snapshot   /   ") + num(data.tick / 20D) + " s";
        screen.mid(source, 248, 21, 192, CYAN);
        screen.box(248, 35, 192, 1, LINE);
        screen.button("<", 248, 40, 21, false, () -> choose(component - 1));
        screen.button(part.symbol + "   " + Appendices.name(part), 272, 40, 144, true, () -> choose(component + 1));
        screen.button(">", 419, 40, 21, false, () -> choose(component + 1));
        double volume = limit * fraction;
        CoreMath.Point p = data.calculate(part, volume, heat);
        String axis = new String[]{"n  (μ)", "x  (%)", "P", "ΔT"}[page];
        screen.label(axis, 249, 59, 46, DIM);
        screen.mid(num(ordinate(p, page)), 297, 59, 90, CYAN);
        screen.label("V (mB)", 393, 59, 46, DIM);
        plot(page);
        screen.label("0", 249, 137, 21, DIM);
        screen.mid("V = " + num(volume) + " mB", 270, 137, 125, INK);
        screen.mid(num(limit), 395, 137, 45, DIM);
        String result = switch (page) {
            case 0 -> "k = " + num(part.muPerMb) + " μ/mB";
            case 1 -> "N = " + num(p.total()) + " μ";
            case 2 -> "w = " + num(part.pressureWeight) + "     Pext = " + num(data.compression);
            default -> "C = " + num(p.capacity()) + "     Q = " + num(heat);
        };
        screen.mid(result, 248, 153, 192, GOLD);
        String calc = switch (page) {
            case 0 -> num(volume) + " × " + num(part.muPerMb) + " ≈ " + num(p.amount()) + " μ";
            case 1 -> p.total() == 0
                    ? screen.tr("Смесь пуста", "Empty mixture")
                    : num(p.amount()) + " / " + num(p.total()) + " ≈ " + num(p.share() * 100) + "%";
            case 2 -> "ρ ≈ " + num(p.density()) + screen.tr("   из них ", "   incl. ") + num(p.contribution()) + " ("
                    + part.symbol + ")";
            default -> "T  " + num(data.temperature) + "  →  " + num(p.temperature());
        };
        screen.mid(calc, 248, 167, 192, INK);
        if (page == 3) {
            screen.button("Q / 2", 248, 182, 58, false, () -> {
                heat = Math.max(1, heat / 2);
                curve[0] = null;
            });
            screen.button("Q × 2", 309, 182, 58, false, () -> {
                heat = Math.min(1e9, heat * 2);
                curve[0] = null;
            });
            screen.button(screen.tr("Сброс", "Reset"), 370, 182, 70, false, () -> {
                heat = 10000;
                fraction = .5;
                curve[0] = null;
            });
        } else
            screen.mid(screen.tr("Тяните точку. ПКМ — исходный объём.", "Drag the point. RMB resets volume."), 248, 184,
                    192, DIM);
        screen.button(screen.tr("Пример", "Example"), 248, 202, 66, data.tick < 0, () -> {
            data = CoreMath.example();
            choose(0);
        });
        screen.button(screen.tr("Снимок ядра", "Take core snapshot"), 317, 202, 123, data.tick >= 0, this::capture);
        screen.button(screen.tr("К пульту", "Station"), 248, 229, 89, false, () -> screen.go(screen.panel.page));
        screen.button(screen.sim.paused ? screen.tr("Продолжить", "Resume") : screen.tr("Пауза", "Pause"), 340, 229,
                100, !screen.sim.paused, screen::toggle);
    }

    private void plot(int page) {
        int x = 254, y = 72, w = 180, h = 58;
        screen.box(x - 6, y - 3, w + 12, h + 7, DARK);
        for (int i = 0; i <= 6; i++)
            screen.box(x + i * 30, y, 1, h, LINE);
        for (int i = 0; i <= 4; i++)
            screen.box(x, y + i * h / 4, w, 1, LINE);
        double top = page == 1 ? 100 : Math.max(1, Math.max(ordinate(curve[0], page), ordinate(curve[w], page)));
        int prev = -1;
        for (int i = 0; i <= w; i++) {
            double v = ordinate(curve[i], page);
            if (!Double.isFinite(v))
                continue;
            int py = y + h - (int) Math.round(h * v / top);
            if (prev < 0)
                prev = py;
            screen.box(x + i, Math.min(prev, py), 1, Math.abs(prev - py) + 1, CYAN);
            prev = py;
        }
        int px = x + (int) Math.round(w * fraction);
        screen.box(px, y, 1, h, GOLD);
        double current = ordinate(data.calculate(substance(), limit * fraction, heat), page);
        if (Double.isFinite(current))
            screen.box(px - 2, y + h - (int) Math.round(current * h / top) - 2, 5, 5, GOLD);
        int legend = page == 3 ? x + w - 48 : x + 2;
        screen.label(num(top), legend, y, 47, INK);
        if (screen.over(x - 5, y - 3, w + 10, h + 7)) {
            int i = Math.min(w, Math.max(0, screen.mx - x));
            screen.tip = "V = " + num(limit * i / w) + " mB    /    " + num(ordinate(curve[i], page));
        }
        screen.hit(x - 5, y - 3, w + 10, h + 7, () -> {
            if (screen.click == 1) {
                fraction = .5;
                return;
            }
            screen.input.startDrag(() -> fraction = Math.max(0, Math.min(1, (screen.mx - x) / (double) w)));
        });
    }
}
