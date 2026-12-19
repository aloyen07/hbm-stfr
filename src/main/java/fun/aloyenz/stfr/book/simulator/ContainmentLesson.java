package fun.aloyenz.stfr.book.simulator;

import java.util.Map;

import fun.aloyenz.stfr.reactor.experiment.ShieldLoad;
import fun.aloyenz.stfr.reactor.simulation.BookSimulation;

/** Sandbox for a point on the pressure / speed plane, separate from the timeline. */
final class ContainmentLesson {

    static final int WIDTH = 160, HEIGHT = 80;
    static final int[] PALETTE = {0xff176e70, 0xff285077, 0xffa96e26, 0xff963c48};
    static final int[][] PRESETS = {{100000, 3600000}, {60000, 930000}, {168000, 2000000}, {120000, 3300000},
            {165000, 6600000}};
    record Page(String title, String intro, String equation, String notation, String task) {

    }
    private static final Page[] RU = {new Page("Давление и MSSR",
            "Давление P нагружает щит. Вращение ядра снимает часть этой нагрузки.", "mssr",
            "M — показатель MSSR. Каждые 2 500 RPM дают одну ступень."
                    + " Скобки с плюсом заменяют отрицательное число нулём.",
            "При P = 3 600 000 увеличьте скорость со 100 до 150 тысяч RPM. Вклад давления упадёт с 20 до нуля."),
            new Page("Жёсткость поля",
                    "Уменьшать давление бесконечно нельзя. Ниже миллиона появляется нагрузка жёсткости.", "rigidity",
                    "Каждая полная тысяча недостающего давления добавляет один пункт. Округляем вниз.",
                    "Тяните точку вниз. При P = 900 000 одна жёсткость уже даёт 100%. MSSR её не снижает."),
            new Page("Цена вращения", "Само вращение тоже нагружает щит. Направление не влияет на нагрузку.",
                    "spin_load",
                    "Каждые 4 000 RPM дают один пункт. Сверх 160 000 RPM добавляется ещё по пункту за каждые 200 RPM.",
                    "Сравните 160 и 172 тысячи RPM. Выигрыш от MSSR не всегда покрывает затраты на вращение."),
            new Page("Карта устойчивости",
                    "По горизонтали — скорость ядра, по вертикали — давление. Цвет показывает сумму трёх нагрузок.",
                    "total_load",
                    "При 85% срабатывает предупреждение. От 100% "
                            + "начинается перегрузка. Цвет учитывает только нагрузку.",
                    "Для штатной остановки нужны нагрузка до 20% "
                            + "включительно и щит от 60%. Проверьте и все шесть секций."),
            new Page("Запас щита",
                    "Нагрузка S и запас щита H — разные величины. Ниже 100% щит может восстанавливаться.",
                    "shield_gain",
                    "За тик при S < 100%, c > 0 и рабочих секциях. При "
                            + "покрытии c = 75% запас постоянен. Предел H — 100%.",
                    "Прогноз на 60 с при постоянной нагрузке. При перегрузке "
                            + "восстановление прекращается. Снижайте S на карте.")};
    private static final Page[] EN = {
            new Page("Pressure and MSSR", "Pressure P loads the shield. Core rotation offsets part of that load.",
                    "mssr",
                    "M is MSSR. Each 2,500 RPM adds one step. Brackets with a plus replace negative values with zero.",
                    "At P = 3,600,000 raise speed from 100 to 150 thousand RPM. Pressure load drops from 20 to zero."),
            new Page("Field rigidity",
                    "Lower pressure is not always better. Below one million, rigidity starts adding stress.",
                    "rigidity", "Each full thousand below the threshold adds one point. Round down.",
                    "Drag down to P = 900,000. Rigidity alone reaches 100%. MSSR cannot reduce it."),
            new Page("Cost of spin", "Rotation itself loads the shield. Direction does not affect stress.", "spin_load",
                    "Every 4,000 RPM adds a point. Above 160,000 RPM each extra 200 RPM adds another point.",
                    "Compare 160 and 172 thousand RPM. Extra spin can cost more than the MSSR benefit."),
            new Page("Stability map",
                    "Speed runs horizontally, pressure vertically. Colour shows the sum of three loads.", "total_load",
                    "Warnings start at 85%. Overload begins at 100%. Colour describes stress alone.",
                    "Normal shutdown requires stress at or below 20% "
                            + "and at least 60% shield. Check all six sections too."),
            new Page("Shield reserve",
                    "Stress S and shield integrity H are different. Recovery is possible below 100% stress.",
                    "shield_gain",
                    "Per tick with S below 100%, working sections and "
                            + "electrode coverage c > 0. At 75% losses equal recovery.",
                    "Forecast for 60 s at fixed load. Overload stops recovery. Lower stress on the map.")};

    double rpm, pressure, shield, coverage;
    int working;
    long tick;
    boolean zoom;
    private double maxRpm, maxP, minP;
    private final int[] pixels = new int[WIDTH * HEIGHT];

    ContainmentLesson(int page) {
        example(page);
    }

    Page text(int page, boolean ru) {
        Page base = (ru ? RU : EN)[page];
        if (page != 4)
            return base;
        if (working == 0 || coverage == 0)
            return new Page(base.title, base.intro, "shield_off",
                    ru
                            ? "Без секций или покрытия теряется ещё один пункт за "
                                    + "тик при H от 1%. Здесь показана только эта потеря."
                            : "Without sections or coverage, H loses an extra "
                                    + "point per tick at H ≥ 1%. Only this term is shown.",
                    base.task);
        if (load().total() >= 100)
            return new Page(base.title, base.intro, "shield_loss",
                    ru
                            ? "Потеря за тик при H от 1%. Чем меньше доля электродов c, тем быстрее падает запас."
                            : "Loss per tick for H ≥ 1%. Lower electrode coverage c depletes the shield faster.",
                    base.task);
        return base;
    }

    ShieldLoad load() {
        return ShieldLoad.at(rpm, pressure);
    }

    void example(int page) {
        rpm = PRESETS[page][0];
        pressure = PRESETS[page][1];
        shield = 80;
        coverage = 1;
        working = 6;
        tick = -1;
        fit(page);
    }

    void snapshot(BookSimulation s, int page) {
        Map<String, Double> v = s.values();
        rpm = Math.abs(v.get("RPM"));
        pressure = v.get("CPRESS");
        shield = s.shield();
        coverage = s.supply[8] / 100D;
        working = s.working();
        tick = s.ticks;
        fit(page);
    }

    static int band(double stress) {
        return stress <= 20 ? 0 : stress < 85 ? 1 : stress < 100 ? 2 : 3;
    }

    void fit(int page) {
        zoom = page == 1 && pressure >= 850000 && pressure <= 1150000;
        maxRpm = Math.max(180000, rpm);
        minP = zoom ? 850000 : Math.min(700000, pressure);
        maxP = zoom ? 1150000 : Math.max(7500000, pressure);
        for (int y = 0; y < HEIGHT; y++)
            for (int x = 0; x < WIDTH; x++)
                pixels[y * WIDTH + x] = PALETTE[band(ShieldLoad.at(speedAt(x), pressureAt(y)).total())];
    }

    int color(int x, int y) {
        return pixels[y * WIDTH + x];
    }

    double speedAt(int x) {
        return maxRpm * Math.max(0, Math.min(WIDTH - 1, x)) / (WIDTH - 1);
    }

    double pressureAt(int y) {
        return maxP - (maxP - minP) * Math.max(0, Math.min(HEIGHT - 1, y)) / (HEIGHT - 1);
    }

    int x() {
        return (int) Math.round((WIDTH - 1) * rpm / maxRpm);
    }

    int y() {
        return (int) Math.round((HEIGHT - 1) * (maxP - pressure) / (maxP - minP));
    }

    void select(int x, int y) {
        rpm = Math.round(speedAt(x));
        pressure = Math.round(pressureAt(y));
    }

    /** Stop at shield loss: no emergency is simulated by this projection. */
    double[] forecast() {
        double[] points = new double[151];
        ShieldLoad load = load();
        double h = shield;
        points[0] = h;
        for (int i = 1; i < points.length; i++) {
            for (int t = 0; t < 8 && h >= 1; t++)
                h = load.advance(h, working, coverage);
            points[i] = h;
        }
        return points;
    }
}
