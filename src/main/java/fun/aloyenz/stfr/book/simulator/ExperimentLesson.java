package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.BalanceLesson.*;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.experiment.FeedbackTrial;
import fun.aloyenz.stfr.reactor.experiment.MixtureProbe;
import fun.aloyenz.stfr.reactor.simulation.BalanceExperiment;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

final class ExperimentLesson {

    private static final String[] EQUATIONS = {"masslaw", "ratio", "shared", "ash", "blend", "feedback", "fixedpoint",
            "lag", "swing"};

    final BalanceExperiment data;
    final MixtureProbe mix;
    final FeedbackTrial trial;
    static SimulatorLessons.Page text(SimulatorLessons lessons, int index) {
        return lessons.page(EQUATIONS[index]);
    }

    final String[][] ids = {{"deuterium", "tritium", "helium3"}, {"deuterium", "helium3", "tritium"}};
    final int[][] weights = {{50, 50, 0}, {50, 50, 0}};
    final List<String> fuels = new ArrayList<>();
    int page, marker, metric, edit, delay;
    double theta, gain, peak;
    boolean original;
    Point[] points;
    ExperimentLesson(BalanceExperiment data, int index) {
        this.data = data;
        trial = new FeedbackTrial(data);
        mix = data.mixture.mixtures();
        for (var r : CompositeRegistry.current().reactions)
            if (r.enabled)
                for (String id : r.reactants.keySet())
                    if (!fuels.contains(id))
                        fuels.add(id);
        original = data.tick >= 0;
        turn(index);
    }

    void turn(int n) {
        page = n;
        marker = n >= 6 ? 120 : 90;
        theta = data.tick < 0 ? .6 : Math.min(2.1, data.mixture.temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL);
        gain = n < 7 ? 2 : 6;
        delay = n == 7 ? 80 : n == 8 ? 220 : 0;
        points = null;
    }

    Map<String, Double> blend(int side) {
        if (side == 1 && original)
            return mix.original;
        Map<String, Double> parts = new LinkedHashMap<>();
        for (int i = 0; i < 3; i++)
            parts.merge(ids[side][i], (double) weights[side][i], Double::sum);
        return parts;
    }

    double measure(MixtureProbe.Sample s) {
        return metric == 0 ? s.power() : metric == 1 ? s.consumption() : s.heat();
    }

    double axis(int i) {
        return switch (page) {
            case 4 -> i * 2.1 / 180;
            case 5 -> (i - 90) / 3D;
            case 6 -> i * .05;
            case 7, 8 -> i * .5;
            default -> i * 100D / 180;
        };
    }

    void calculate() {
        if (points != null)
            return;
        points = new Point[181];
        if (page >= 6) {
            var a = trial.run(gain, delay);
            var b = page == 8 ? new double[a.length] : trial.run(page == 6 ? -gain : gain, 0);
            peak = 0;
            for (int i = 1200; i < a.length; i++)
                peak = Math.max(peak, Math.abs(a[i]));
            int stride = page == 6 ? 1 : 10;
            for (int i = 0; i <= 180; i++)
                points[i] = new Point(a[i * stride], b[i * stride], 0, 0);
            return;
        }
        var dt = Map.of("deuterium", 1D, "tritium", 1D);
        var ref = mix.sample(dt, theta);
        double baseline = page == 1 ? mix.sample(dt, .6).dt() : 0;
        var a = blend(0);
        var b = blend(1);
        for (int i = 0; i <= 180; i++) {
            double x = i / 180D;
            points[i] = switch (page) {
                case 0 -> new Point(mix.sample(dt, theta, x).dt(), ref.dt() * x, 0, 0);
                case 1 -> new Point(baseline > 0
                        ? mix.sample(Map.of("deuterium", x, "tritium", 1 - x), theta).dt() * 100 / baseline
                        : 0, 200 * Math.min(x, 1 - x), 0, 0);
                case 2 -> {
                    var s = mix.sample(Map.of("deuterium", 1D, "tritium", 1 - x, "helium3", x), theta);
                    yield new Point(s.dt(), s.he3(), 0, 0);
                }
                case 3 ->
                    new Point(mix.sample(Map.of("deuterium", 1 - x, "tritium", 1 - x, "helium4", 2 * x), theta).power(),
                            ref.power(), 0, 0);
                case 4 -> new Point(measure(mix.sample(a, axis(i))), measure(mix.sample(b, axis(i))), 0, 0);
                default -> new Point(trial.drift(axis(i), gain), 0, 0, 0);
            };
        }
    }
}
