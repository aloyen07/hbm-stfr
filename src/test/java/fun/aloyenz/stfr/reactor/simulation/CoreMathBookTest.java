package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.experiment.CoreMath;

class CoreMathBookTest {

    @Test
    void workedExample() {
        var data = CoreMath.example();
        var d = data.components.get(0);
        var p = data.calculate(d, 24, 10000);
        assertEquals(100000, p.amount(), 1e-7);
        assertEquals(.8, p.share(), 1e-7);
        assertEquals(10 * (100000 + 25000 * data.components.get(1).pressureWeight), p.pressure(), 1e-7);
        assertEquals(30000000 + 1e8 / p.capacity(), p.temperature(), 1e-7);
        assertTrue(data.calculate(d, 48, 10000).temperature() < p.temperature());
    }

    @Test
    void snapshotIsolatedFromTimeline() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        var data = sim.state.mathSnapshot();
        var d = data.components.get(0);
        var p = data.calculate(d, data.amount(d) / d.muPerMb, 0);
        assertEquals(sim.state.values().get("CTEMP"), p.temperature(), 1e-6);
        sim.step();
        assertEquals(p, data.calculate(d, data.amount(d) / d.muPerMb, 0));
    }
}
