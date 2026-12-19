package fun.aloyenz.stfr.book.simulator;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.experiment.ShieldLoad;

class ContainmentBookTest {

    @Test
    void floorsAndSign() {
        assertEquals(39, ShieldLoad.at(99999, 3600000).mssr());
        var load = ShieldLoad.at(100000, 3600000);
        assertEquals(40, load.mssr());
        assertEquals(20, load.pressure());
        assertEquals(25, load.spin());
        assertEquals(45, load.total());
        assertEquals(load, ShieldLoad.at(-100000, 3600000));
        assertEquals(0, ShieldLoad.at(150000, 3600000).pressure());
        assertEquals(40, ShieldLoad.at(160199, 1000000).spin());
        assertEquals(41, ShieldLoad.at(160200, 1000000).spin());
        assertEquals(100, ShieldLoad.at(60000, 900000).rigidity());
        assertEquals(0, ShieldLoad.at(60000, 999001).rigidity());
    }

    @Test
    void bandsAndCoordinates() {
        assertEquals(0, ContainmentLesson.band(20));
        assertEquals(1, ContainmentLesson.band(21));
        assertEquals(1, ContainmentLesson.band(84));
        assertEquals(2, ContainmentLesson.band(85));
        assertEquals(3, ContainmentLesson.band(100));
        for (int page = 0; page < 5; page++) {
            var lab = new ContainmentLesson(page);
            lab.select(100, 40);
            assertEquals(100, lab.x());
            assertEquals(40, lab.y());
            assertEquals(ContainmentLesson.PALETTE[ContainmentLesson.band(lab.load().total())], lab.color(100, 40));
        }
    }

    @Test
    void shieldForecast() {
        var lab = new ContainmentLesson(0);
        assertEquals("shield_gain", lab.text(4, true).equation());
        assertEquals(92, lab.forecast()[150], 1e-8);
        lab.coverage = .75;
        assertEquals(80, lab.forecast()[150], 1e-8);
        lab.coverage = .5;
        assertTrue(lab.forecast()[150] < 80);
        lab.example(4);
        assertEquals("shield_loss", lab.text(4, true).equation());
        assertEquals(56, lab.forecast()[150], 1e-8);
        lab.working = 0;
        assertEquals("shield_off", lab.text(4, true).equation());
        assertTrue(lab.forecast()[150] < 1);
    }
}
