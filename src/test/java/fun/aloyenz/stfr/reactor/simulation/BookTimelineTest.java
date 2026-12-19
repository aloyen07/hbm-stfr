package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

class BookTimelineTest {

    @Test
    void rewindAndSave(@TempDir Path dir) throws Exception {
        BookTimeline sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart(), () -> sim.events + " " + sim.state.values());
        for (int i = 0; i < 1603; i++)
            sim.step();
        var values = sim.state.values();
        long end = sim.end;
        assertEquals(2400, end - sim.first());
        sim.seek(end - 127);
        Path file = dir.resolve("test.gz");
        BookTimeline.write(file, sim);
        sim.seek(end);
        assertEquals(values, sim.state.values());
        var restored = BookTimeline.load(file);
        assertTrue(restored.paused);
        assertEquals(end, restored.end);
        restored.step();
        assertEquals(end - 126, restored.end);
        for (int i = 0; i < 126; i++)
            restored.step();
        assertEquals(values, restored.state.values());
    }

    @Test
    void manualAndFastStartAgree() {
        var manual = new BookTimeline(new SteamRecipe(1, 100));
        var state = manual.state;
        assertFalse(state.pulse());
        state.key = true;
        assertTrue(state.pulse());
        for (int i = 0; i < 100; i++)
            manual.step();
        assertEquals(BREAKERS, state.phase);
        state.breakers = 16383;
        assertFalse(state.pulse());
        state.breakers = 32767;
        assertTrue(state.pulse());
        var fast = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(fast.fastStart());
        while (manual.cursor < fast.cursor)
            manual.step();
        assertEquals(fast.state.values(), state.values());
        assertEquals(RUNNING, state.phase);
        Arrays.fill(state.broken, true);
        manual.changed("test");
        manual.step();
        assertEquals(ACCIDENT, state.phase);
        assertTrue(manual.paused);
        long end = manual.end;
        manual.step();
        assertEquals(end, manual.end);
        manual.seek(end - 1);
        Arrays.fill(manual.state.broken, false);
        manual.changed("repair");
        manual.step();
        assertEquals(RUNNING, manual.state.phase);
    }

    @Test
    void shutdownAndCancellation() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        assertTrue(sim.fastStart());
        sim.state.key = false;
        for (int i = 0; i < 5000 && sim.state.values().get("SSTRESS") > 19; i++)
            sim.step();
        assertTrue(sim.state.pulse(), () -> sim.state.values().toString());
        sim.changed("stop");
        for (int i = 0; i < 20; i++)
            sim.step();
        sim.state.key = true;
        sim.changed("cancel");
        sim.step();
        assertEquals(RUNNING, sim.state.phase);
        sim.state.key = false;
        for (int i = 0; i < 5000 && sim.state.values().get("SSTRESS") > 19; i++)
            sim.step();
        assertTrue(sim.state.pulse(), () -> sim.state.values().toString());
        sim.changed("stop");
        for (int i = 0; i < 465; i++)
            sim.step();
        assertNotEquals(0f, sim.state.rotorDegrees());
        sim.step();
        assertEquals(0f, sim.state.rotorDegrees());
        for (int i = 466; i < 1140; i++)
            sim.step();
        assertEquals(0f, sim.state.rotorDegrees());
        assertEquals(OFFLINE, sim.state.phase);
        assertEquals(0, sim.state.breakers);
        assertEquals(0D, sim.state.values().get("CORE"));
    }

    @Test
    void prerequisites() {
        var sim = new BookTimeline(new SteamRecipe(1, 100));
        sim.state.broken[1] = true;
        assertFalse(sim.fastStart());
        sim.state.broken[1] = false;
        sim.state.supply[1] = 0;
        assertFalse(sim.fastStart());
        assertEquals(OFFLINE, sim.state.phase);
    }
}
