package fun.aloyenz.stfr.book.simulator;

import fun.aloyenz.stfr.reactor.simulation.PhysicsExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** One independent set of probe controls per chapter. */
final class PhysicsLesson {

    private static final String[] EQUATIONS = {"rate", "suppression", "consumption", "release", "torque", "drag",
            "spin", "balance"};

    final boolean spin;
    PhysicsExperiment data;
    int page, source, drive, workers, suppression;
    double pressure, theta, time, speed;
    private double[] samples;
    private double selected = Double.NaN, reading;
    private PhysicsExperiment.Burn selectedBurn;
    private void invalidate() {
        selected = Double.NaN;
        samples = null;
    }
    private static final double NOMINAL = StfrCoreSimulation.CORE_TEMP_NOMINAL;

    PhysicsLesson(boolean spin, int page) {
        this.spin = spin;
        this.page = page;
        load(PhysicsExperiment.example(false), 0);
    }

    SimulatorLessons.Page spread(SimulatorLessons lessons) {
        return spread(lessons, page);
    }

    SimulatorLessons.Page spread(SimulatorLessons lessons, int index) {
        return lessons.page(EQUATIONS[index + (spin ? 4 : 0)]);
    }

    void load(PhysicsExperiment snapshot, int source) {
        data = snapshot;
        this.source = source;
        drive = data.offset;
        pressure = data.pressure;
        workers = data.stabilizers;
        suppression = data.suppression;
        theta = data.temperature / NOMINAL;
        time = 120;
        speed = source == 2 ? Math.abs(data.rotation) / 1000 : 100000;
        invalidate();
    }

    void changePage(int index) {
        page = Math.floorMod(index, 4);
        invalidate();
    }

    double min() {
        return spin && (page == 0 || page == 3) ? -100 : 0;
    }

    double max() {
        if (!spin)
            return page == 1 ? 100 : Math.max(2.1, data.temperature / NOMINAL);
        return switch (page) {
            case 1 -> Math.max(100000, data.pressure);
            case 2 -> 600;
            default -> 100;
        };
    }

    double x() {
        if (!spin)
            return page == 1 ? suppression : theta;
        return switch (page) {
            case 1 -> pressure;
            case 2 -> time;
            default -> drive;
        };
    }

    void select(double value) {
        double n = Math.max(min(), Math.min(max(), value));
        if (!spin) {
            if (page == 1)
                suppression = (int) Math.round(n);
            else
                theta = n;
        } else if (page == 1)
            pressure = n;
        else if (page == 2)
            time = n;
        else
            drive = (int) Math.round(n);
    }

    void setControl(double fraction) {
        double f = Math.max(0, Math.min(1, fraction));
        if (!spin) {
            if (page == 1)
                theta = f * Math.max(2.1, data.temperature / NOMINAL);
            else
                suppression = (int) Math.round(100 * f);
        } else
            switch (page) {
                case 0 -> workers = (int) Math.round(f * 4);
                case 1 -> speed = f * Math.max(200000, Math.abs(data.rotation) / 1000);
                case 2 -> drive = (int) Math.round(200 * f) - 100;
                case 3 -> pressure = f * Math.max(100000, data.pressure);
            }
        invalidate();
    }

    double control() {
        if (!spin)
            return page == 1 ? theta / Math.max(2.1, data.temperature / NOMINAL) : suppression / 100D;
        return switch (page) {
            case 0 -> workers / 4D;
            case 1 -> speed / Math.max(200000, Math.abs(data.rotation) / 1000);
            case 2 -> (drive + 100) / 200D;
            default -> pressure / Math.max(100000, data.pressure);
        };
    }

    double current() {
        if (selected != x()) {
            selected = x();
            if (spin)
                reading = value(selected);
            else {
                selectedBurn = data.burn(theta * NOMINAL, suppression);
                reading = ordinate(selectedBurn);
            }
        }
        return reading;
    }

    PhysicsExperiment.Burn burn() {
        current();
        return selectedBurn;
    }

    double equilibrium() {
        double limit = 4 * (Math.abs(drive) * 120D * workers - 50) - 1 - pressure;
        return limit >= 3000 ? Math.copySign(limit, drive) : Double.NaN;
    }

    double value(double n) {
        if (spin)
            return switch (page) {
                case 0 -> 120D * workers * Math.round(n);
                case 1 -> Math.abs(PhysicsExperiment.change(speed * 1000, n, 0, workers));
                case 2 -> data.project((int) Math.round(n * 20), drive, workers, pressure);
                default -> data.project(12000, (int) Math.round(n), workers, pressure);
            };
        var burn = page == 1 ? data.burn(theta * NOMINAL, (int) Math.round(n)) : data.burn(n * NOMINAL, suppression);
        return ordinate(burn);
    }

    private double ordinate(PhysicsExperiment.Burn burn) {
        return switch (page) {
            case 2 -> burn.deuterium() + burn.tritium();
            case 3 -> burn.energy();
            default -> burn.rate();
        };
    }

    double[] samples() {
        if (samples == null) {
            samples = new double[181];
            for (int i = 0; i < samples.length; i++)
                samples[i] = value(min() + (max() - min()) * i / 180);
        }
        return samples;
    }
}
