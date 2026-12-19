package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.experiment.FeedbackTrial;

class ExperimentBookTest {

    private final BalanceExperiment data = new BookSimulation(new SteamRecipe(1, 100)).balance(true);

    @Test
    void equalRatiosAndEmptySamples() {
        var probe = data.mixture.mixtures();
        var dt = Map.of("deuterium", 1D, "tritium", 1D);
        var result = probe.sample(dt, .6);
        assertEquals(result, probe.sample(Map.of("deuterium", 50D, "tritium", 50D), .6));
        assertTrue(result.dt() > 0 && result.heat() > 0 && result.consumption() > 0);
        assertEquals(0, probe.sample(Map.of("deuterium", 0D), .6).power());
        assertTrue(probe.sample(dt, .6, .5).dt() < result.dt() * .4);
        assertEquals(150000, probe.original.get("deuterium"));
    }

    @Test
    void competingChannelsAndDilution() {
        var mix = data.mixture.mixtures();
        var both = mix.sample(Map.of("deuterium", 2D, "tritium", 1D, "helium3", 1D), 1);
        assertTrue(both.dt() > 0 && both.he3() > 0);
        var clean = mix.sample(Map.of("deuterium", 1D, "tritium", 1D), .6);
        var ash = mix.sample(Map.of("deuterium", 1D, "tritium", 1D, "helium4", 2D), .6);
        assertTrue(ash.power() < clean.power());
    }

    @Test
    void feedbackAndDelay() {
        var trial = new FeedbackTrial(data);
        assertEquals(0, trial.drift(0, 2));
        assertTrue(trial.drift(5, 2) < 0 && trial.drift(5, -2) > 0);
        var delayed = trial.run(6, 80);
        var open = trial.run(0, 0);
        assertEquals(open[80], delayed[80]);
        assertTrue(delayed[81] < open[81]);
        assertTrue(Math.abs(trial.run(2, 0)[1800]) < 1);
        assertTrue(Math.abs(trial.run(-2, 0)[1800]) > 15);
    }
}
