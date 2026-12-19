package fun.aloyenz.stfr.book.simulator;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.simulation.PhysicsExperiment;

class PhysicsBookTest {

    @Test
    void burnUsesOneIndependentTick() {
        var dd = PhysicsExperiment.example(false);
        var base = dd.burn(dd.temperature, 50);
        assertTrue(base.rate() > 0);
        assertEquals(base.rate(), base.deuterium(), 1e-7);
        assertEquals(0, dd.burn(dd.temperature, 100).rate());
        assertEquals(0, dd.burn(0, 0).rate());
        assertEquals(base, dd.burn(dd.temperature, 50));
        var dt = PhysicsExperiment.example(true);
        var burn = dt.burn(dt.temperature, 50);
        assertTrue(burn.tritium() > 0);
        assertTrue(burn.deuterium() >= burn.tritium());
        assertTrue(burn.energy() > 0);
    }

    @Test
    void signedRotationAndBalance() {
        var lab = new PhysicsLesson(true, 3);
        double limit = lab.equilibrium();
        assertEquals(0, PhysicsExperiment.change(limit * 1000, lab.pressure, lab.drive, 6), 1e-8);
        lab.select(-70);
        assertEquals(-limit, lab.equilibrium());
        assertTrue(lab.value(-70) < 0);
        assertEquals(0, PhysicsExperiment.change(-limit * 1000, lab.pressure, -70, 4), 1e-8);
        lab.select(0);
        assertTrue(Double.isNaN(lab.equilibrium()));
        assertEquals(-10, PhysicsExperiment.change(100, 0, 0, 4));
    }

    @Test
    void changingSectionsUpdatesTheSelectedPointAndCurve() {
        var lab = new PhysicsLesson(true, 0);
        lab.select(-70);
        assertEquals(-33600, lab.current());
        lab.setControl(0);
        assertEquals(0, lab.current(), 1e-9);
        assertEquals(0, lab.samples()[0], 1e-9);
        lab.setControl(.5);
        assertEquals(-16800, lab.current());
        assertEquals(-24000, lab.samples()[0]);
        lab.changePage(2);
        assertEquals(-70, lab.drive);
        assertEquals(lab.value(lab.x()), lab.current());
    }

    @Test
    void graphsTrackControlChanges() {
        for (boolean spin : new boolean[]{true, false}) {
            var lab = new PhysicsLesson(spin, 0);
            for (int i = 0; i < 4; i++) {
                lab.changePage(i);
                lab.setControl(.4);
                double[] points = lab.samples();
                assertEquals(lab.value(lab.min()), points[0]);
                assertEquals(lab.value(lab.max()), points[180], 1e-6);
                for (double n : points)
                    assertTrue(Double.isFinite(n));
            }
        }
    }
}
