package fun.aloyenz.stfr.reactor.experiment;

import fun.aloyenz.stfr.reactor.simulation.BalanceExperiment;

/**
 * Local casing model. Heat input balances the initial cooling at the set point. The teaching controller commands flow
 * directly, with an explicit sensor delay.
 */
public final class FeedbackTrial {

    private final BalanceExperiment data;
    public final double target, input;

    public FeedbackTrial(BalanceExperiment data) {
        this.data = data;
        target = data.temperature;
        input = cooling(target, data.flow);
    }

    private double cooling(double t, double flow) {
        return data.removal(t, data.coolant, flow, data.working, data.steam).total();
    }

    public double drift(double error, double gain) {
        double flow = Math.max(0, Math.min(1, data.flow + gain * error / 100));
        return (input - cooling(target + error, flow)) / 10000;
    }

    public double[] run(double gain, int delay) {
        double[] error = new double[1801];
        error[0] = 15;
        for (int i = 0; i < 1800; i++) {
            double observed = i < delay ? 0 : error[i - delay];
            double flow = Math.max(0, Math.min(1, data.flow + gain * observed / 100));
            error[i + 1] = error[i] + (input - cooling(target + error[i], flow)) / 10000;
        }
        return error;
    }
}
