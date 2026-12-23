package fun.aloyenz.stfr.book.simulator;

import fun.aloyenz.stfr.reactor.simulation.BalanceExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Thermal and electrical plots share axis, sampling and snapshot controls. */
final class BalanceLesson {

    private static final String[] EQUATIONS = {"conduct", "inertia", "boil", "secondary", "equilibrium", "ceiling",
            "routing", "direct", "pump", "net"};

    record Point(double first, double second, double a, double b) {

    }
    final boolean energy;
    BalanceExperiment data;
    String fluid;
    int page;
    double x, setting;
    private Point[] plot;
    private Point cached;
    private double selected = Double.NaN;
    double crossing;

    BalanceLesson(boolean energy, int index, BalanceExperiment source) {
        this.energy = energy;
        load(source, index);
    }

    int count() {
        return energy ? 4 : 6;
    }

    int index() {
        return page - (energy ? 6 : 0);
    }

    SimulatorLessons.Page text(SimulatorLessons lessons) {
        return text(lessons, index());
    }

    SimulatorLessons.Page text(SimulatorLessons lessons, int index) {
        return lessons.page(EQUATIONS[index + (energy ? 6 : 0)]);
    }

    void load(BalanceExperiment source, int index) {
        data = source;
        fluid = data.coolant;
        turn(index);
    }

    void turn(int index) {
        page = (energy ? 6 : 0) + Math.floorMod(index, count());
        x = switch (page) {
            case 0 -> data.rpm;
            case 1 -> 10;
            case 2, 4 -> Math.min(max(), data.temperature);
            case 3, 8 -> data.flow * 100;
            case 5 -> data.working;
            case 6 -> data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL;
            default -> data.coverage * 100;
        };
        x = Math.max(0, x);
        setting = switch (page) {
            case 0 -> data.pressure;
            case 1, 4 -> data.input;
            case 2 -> Math.min(data.steam, data.fullSteam());
            case 3, 8 -> Math.max(0, data.temperature);
            default -> data.flow * 100;
        };
        invalidate();
    }

    void cycle(int delta) {
        int i = data.fluids.indexOf(fluid);
        fluid = data.fluids.get(Math.floorMod(i + delta, data.fluids.size()));
        invalidate();
    }

    boolean hasFluid() {
        return page == 1 || page == 3 || page == 4 || page == 5 || page == 8 || page == 9;
    }

    boolean hasSlider() {
        return page != 6 && page != 7;
    }

    double max() {
        return switch (page) {
            case 0 -> Math.max(data.rpm, 180000);
            case 1 -> 30;
            case 2, 4 -> 1000;
            case 5 -> 6;
            case 6 -> Math.max(2.1, data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL);
            default -> 100;
        };
    }

    double limit() {
        return switch (page) {
            case 0 -> Math.max(70000, data.pressure);
            case 1, 4 -> Math.max(90000, data.input * 1.5);
            case 2 -> Math.max(1, data.fullSteam());
            case 3, 8 -> Math.max(1000, data.temperature);
            default -> 100;
        };
    }

    void select(double fraction) {
        x = max() * Math.max(0, Math.min(1, fraction));
        if (page == 5)
            x = Math.round(x);
    }

    void adjust(double fraction) {
        setting = Math.round(limit() * Math.max(0, Math.min(1, fraction)));
        invalidate();
    }

    void invalidate() {
        plot = null;
        selected = Double.NaN;
    }

    Point current() {
        if (x != selected) {
            selected = x;
            cached = sample(x);
        }
        return cached;
    }

    Point[] samples() {
        if (plot == null) {
            plot = new Point[181];
            for (int i = 0; i <= 180; i++)
                plot[i] = sample(max() * i / 180);
            if (page == 4)
                crossing = data.crossing(setting, fluid, data.flow);
        }
        return plot;
    }

    Point sample(double v) {
        switch (page) {
            case 0 : {
                double heat = data.transfer(v, setting);
                return new Point(heat, Double.NaN, heat / 10000, 0);
            }
            case 1 : {
                double out = data.removal(data.temperature, fluid, data.flow, data.working, data.steam).total();
                double slope = (setting - out) / 10000;
                return new Point(data.temperature + v * 20 * slope, data.temperature, out, slope);
            }
            case 2 : {
                var r = data.removal(v, "OFF", 0, data.working, (int) setting);
                return new Point(r.water(), Double.NaN, r.steam(), r.primaryHeat());
            }
            case 3 : {
                var r = data.removal(setting, fluid, v / 100, data.working, data.steam);
                return new Point(r.secondaryHeat(), Double.NaN, r.secondary(), r.primaryHeat());
            }
            case 4 : {
                var r = data.removal(v, fluid, data.flow, data.working, data.steam);
                return new Point(r.total(), setting, setting - r.total(), 0);
            }
            case 5 : {
                var r = data.removal(1000, fluid, setting / 100, (int) Math.round(v), data.steam);
                return new Point(r.total(), data.input, r.primaryHeat(), r.secondaryHeat());
            }
            case 6 : {
                var q = data.mixture.energy(v * StfrCoreSimulation.CORE_TEMP_NOMINAL);
                return new Point(q.gross(), q.core() + q.casing(), q.core(), q.casing());
            }
            case 7 : {
                long gen = data.generation(v / 100);
                return new Point(gen, Double.NaN, data.generation(1), data.efficiency * 100);
            }
            case 8 : {
                long cost = data.auxiliary(fluid, v / 100, setting);
                long heat = data.auxiliary(fluid, 0, setting);
                return new Point(cost, heat, cost - heat, heat);
            }
            default : {
                long output = data.generation(v / 100), cost = data.auxiliary(fluid, setting / 100, data.temperature);
                return new Point(output - cost, 0, output, data.netEfficiency(output - cost));
            }
        }
    }
}
