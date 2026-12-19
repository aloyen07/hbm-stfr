package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

class BalanceBookTest {

    private final BookSimulation state = new BookSimulation(new SteamRecipe(1, 100));

    @Test
    void portLimitsAndWholeBatches() {
        var lab = state.balance(true);
        assertEquals(0, lab.removal(100, "OFF", 0, 6, 1000).total());
        var limited = lab.removal(900, "OFF", 0, 6, 599);
        assertEquals(5, limited.water());
        assertEquals(500, limited.steam());
        assertEquals(33.5, limited.total());
        assertEquals(0, lab.removal(1000, "LEAD", 1, 0, lab.steam).total());
        assertEquals(0, lab.removal(900, "LEAD", 0, 6, 0).secondaryHeat());
        assertTrue(lab.removal(900, "LEAD", 1, 6, 0).secondaryHeat() > 0);
    }

    @Test
    void equilibriumAndTransfer() {
        var lab = state.balance(true);
        double t = lab.crossing(lab.input, lab.coolant, lab.flow);
        assertTrue(t > 100 && t < 1000);
        assertTrue(lab.removal(t, lab.coolant, lab.flow, 6, lab.steam).total() >= lab.input);
        assertTrue(lab.removal(t - .01, lab.coolant, lab.flow, 6, lab.steam).total() < lab.input);
        assertTrue(Double.isNaN(lab.crossing(lab.input, "OFF", 0)));
        assertTrue(lab.transfer(150000, 1000) > lab.transfer(0, 1000));
    }

    @Test
    void outputAndPump() {
        var lab = state.balance(true);
        assertEquals(0, lab.generation(0));
        assertTrue(lab.generation(1) > 0);
        assertEquals(lab.generation(1) / 2, lab.generation(.5));
        assertEquals(40000, lab.auxiliary("LEAD", 1, 700));
        assertEquals(10000, lab.auxiliary("LEAD", .5, 700));
        assertEquals(14000, lab.auxiliary("LEAD", .5, 100));
        assertTrue(lab.netEfficiency(-100) < 0);
        assertEquals(0, lab.auxiliary("OFF", 1, 100));
    }

    @Test
    void snapshotDoesNotAffectTimeline() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        var before = sim.state.values();
        var lab = sim.state.balance(false);
        lab.removal(750, lab.coolant, 1, 6, 10000);
        lab.mixture.energy(50000000);
        lab.auxiliary(lab.coolant, .6, 300);
        assertEquals(before, sim.state.values());
    }
}
