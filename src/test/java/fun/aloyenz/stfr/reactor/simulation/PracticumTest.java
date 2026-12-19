package fun.aloyenz.stfr.reactor.simulation;
import static fun.aloyenz.stfr.reactor.simulation.Practicum.Task.*;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

class PracticumTest {

    private BookTimeline start(Practicum.Task task) {
        return Practicum.prepare(task, new BookTimeline(new SteamRecipe(1, 100)));
    }

    @Test
    void capsuleRules() {
        for (var task : values()) {
            for (String fuel : new String[]{"", "deuterium", "tritium"})
                assertEquals(task == MIX, task.allowsCapsuleChange(fuel));
            assertFalse(task.allowsCapsuleChange("hydrogen"));
        }
    }

    @Test
    void allScenarios() {
        for (var task : values()) {
            var sim = start(task);
            assertTrue(sim.paused);
            assertEquals(sim.first(), sim.end);
            var s = sim.state;
            switch (task) {
                case SHIELD, PRESSURE, POWER -> s.controls[8] = 28;
                case HEAT -> s.controls[11] = 100;
                case START -> {
                    sim.play();
                    for (int i = 0; i < 40; i++)
                        sim.step();
                    assertFalse(sim.paused);
                    assertEquals(Practicum.Result.ACTIVE, sim.attempt.result());
                    s.key = true;
                    assertTrue(s.pulse());
                    for (int i = 0; i < 100; i++)
                        sim.step();
                    s.breakers = 32767;
                    assertTrue(s.pulse());
                }
                case MIX -> {
                    s.load(2, "tritium", 100000);
                    s.load(3, "tritium", 100000);
                }
                case LOSS -> Arrays.fill(s.controls, 3, 6, 38);
                case ECONOMY -> Arrays.fill(s.controls, 2, 6, 25);
                case STOP -> s.key = false;
            }
            sim.changed("controls");
            sim.play();
            for (int i = 0; i < 6000 && !sim.paused; i++) {
                if (task == STOP && s.phase == BookSimulation.Phase.RUNNING && s.pulse())
                    sim.changed("SSTB");
                sim.step();
            }
            assertEquals(Practicum.Result.PASS, sim.attempt.result(), task.name());
            assertTrue(sim.paused);
        }
    }

    @Test
    void abortedStartStillFails() {
        var sim = start(START);
        sim.state.key = true;
        assertTrue(sim.state.pulse());
        sim.play();
        sim.step();
        sim.state.key = false;
        sim.step();
        assertTrue(sim.paused);
        assertEquals(Practicum.Result.STOPPED, sim.attempt.result());
    }

    @Test
    void passiveRunDoesNotPass() {
        for (var task : values()) {
            var sim = start(task);
            sim.play();
            for (int i = 0; i < 5000 && !sim.paused; i++)
                sim.step();
            assertNotEquals(Practicum.Result.PASS, sim.attempt.result(), task.name());
        }
    }

    @Test
    void historyAndResume(@TempDir Path dir) throws Exception {
        var sim = start(POWER);
        sim.state.controls[8] = 28;
        sim.changed("restore");
        for (int i = 0; i < 400; i++)
            sim.step();
        assertEquals(400, sim.attempt.held());
        sim.seek(sim.first());
        assertThrows(IllegalStateException.class, sim::play);
        assertThrows(IllegalStateException.class, sim::step);
        var path = dir.resolve("auto.gz");
        BookTimeline.write(path, sim);
        assertNull(BookTimeline.loadExperiment(path).attempt);
        sim = BookTimeline.load(path);
        assertTrue(sim.paused);
        assertEquals(400, sim.attempt.held());
        sim.seek(sim.end);
        sim.play();
        for (int i = 0; i < 800; i++)
            sim.step();
        assertTrue(sim.paused);
        assertEquals(Practicum.Result.PASS, sim.attempt.result());
    }

    @Test
    void interruptionResetsTimer() {
        var sim = start(POWER);
        sim.state.controls[8] = 28;
        for (int i = 0; i < 100; i++)
            sim.step();
        assertEquals(100, sim.attempt.held());
        sim.state.controls[8] = 0;
        for (int i = 0; i < 200; i++)
            sim.step();
        assertEquals(0, sim.attempt.held());
        Arrays.fill(sim.state.broken, true);
        sim.play();
        sim.step();
        assertTrue(sim.paused);
        assertEquals(Practicum.Result.ACCIDENT, sim.attempt.result());
    }
}
