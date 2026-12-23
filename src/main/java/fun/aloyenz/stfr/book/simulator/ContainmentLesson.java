package fun.aloyenz.stfr.book.simulator;
import java.util.Map;

import net.minecraft.client.resources.I18n;

import fun.aloyenz.stfr.reactor.experiment.ShieldLoad;
import fun.aloyenz.stfr.reactor.simulation.BookSimulation;

/** Sandbox for a point on the pressure / speed plane, separate from the timeline. */
final class ContainmentLesson {

    private static final String[] EQUATIONS = {"mssr", "rigidity", "spin_load", "total_load", "shield_gain"};

    static final int WIDTH = 160, HEIGHT = 80;
    static final int[] PALETTE = {0xff176e70, 0xff285077, 0xffa96e26, 0xff963c48};
    static final int[][] PRESETS = {{100000, 3600000}, {60000, 930000}, {168000, 2000000}, {120000, 3300000},
            {165000, 6600000}};
    double rpm, pressure, shield, coverage;
    int working;
    long tick;
    boolean zoom;
    private double maxRpm, maxP, minP;
    private final int[] pixels = new int[WIDTH * HEIGHT];

    ContainmentLesson(int page) {
        example(page);
    }

    SimulatorLessons.Page text(int page, SimulatorLessons lessons) {
        SimulatorLessons.Page base = lessons.page(EQUATIONS[page]);
        String equation = equation(page);
        if (equation.equals(base.equation()))
            return base;
        return new SimulatorLessons.Page(base.title(), base.intro(), equation,
                I18n.format("book.hbmstfr.simulator.note." + equation), base.task());
    }

    String equation(int page) {
        if (page == 4) {
            if (working == 0 || coverage == 0)
                return "shield_off";
            if (load().total() >= 100)
                return "shield_loss";
        }
        return EQUATIONS[page];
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
