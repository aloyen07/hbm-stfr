package fun.aloyenz.stfr.book.simulator;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SimulatorInteractionTest {

    @Test
    void lastWidgetWinsAndRightEdgeIsExclusive() {
        SimulatorInput input = new SimulatorInput();
        List<Integer> clicks = new ArrayList<>();
        input.hit(0, 0, 20, 20, () -> clicks.add(1));
        input.hit(5, 5, 10, 10, () -> clicks.add(2));
        input.click(5, 5);
        input.click(15, 5);
        input.clearHits();
        input.click(5, 5);
        assertEquals(List.of(2, 1), clicks);
    }

    @Test
    void releaseStopsDragAndRepeatAndFiresOnce() {
        SimulatorInput input = new SimulatorInput();
        StringBuilder events = new StringBuilder();
        input.hold(() -> events.append('h'));
        for (int i = 0; i < 4; i++)
            input.tick();
        input.startDrag(() -> events.append('d'));
        input.onRelease(() -> events.append('r'));
        input.move();
        input.finish();
        input.finish();
        input.move();
        for (int i = 0; i < 4; i++)
            input.tick();
        assertEquals("hhddr", events.toString());
    }

    @Test
    void cameraLimitsAndResetPreserveCut() {
        SimulatorCamera camera = new SimulatorCamera();
        camera.nextCut();
        camera.rotate(45, -130);
        assertEquals(-90f, camera.pitch());
        for (int i = 0; i < 50; i++)
            camera.scroll(1);
        assertEquals(16f, camera.zoom());
        for (int i = 0; i < 50; i++)
            camera.scroll(-1);
        assertEquals(2f, camera.zoom());
        camera.reset();
        assertEquals(1, camera.cut());
        assertEquals(32f, camera.yaw());
        assertEquals(20f, camera.pitch());
        assertEquals(3.25f, camera.zoom());
    }
}
