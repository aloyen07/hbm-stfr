package fun.aloyenz.stfr.book.simulator;

import java.util.ArrayList;
import java.util.List;

import fun.aloyenz.stfr.logic.signal.StfrSignalRepeater;

final class SimulatorInput {

    private record Hit(int x, int y, int w, int h, Runnable action) {

    }
    private final List<Hit> hits = new ArrayList<>();
    private final StfrSignalRepeater repeater = new StfrSignalRepeater();
    private Runnable repeat;
    private Runnable drag, release;

    void onDrag(Runnable action) {
        drag = action;
    }

    void onRelease(Runnable action) {
        release = action;
    }

    void startDrag(Runnable action) {
        onDrag(action);
        move();
    }

    void clearHits() {
        hits.clear();
    }

    void hit(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
    }

    void click(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                h.action.run();
                return;
            }
        }
    }

    void activate(int x, int y) {
        hits.stream().filter(h -> h.x == x && h.y == y).findFirst().orElseThrow().action.run();
    }

    void hold(Runnable action) {
        repeat = action;
        repeater.reset(0);
        action.run();
    }

    void tick() {
        if (repeat != null && repeater.tick(0, true, 4))
            repeat.run();
    }

    void move() {
        if (drag != null)
            drag.run();
    }

    void cancel() {
        drag = repeat = release = null;
    }

    void finish() {
        Runnable action = release;
        cancel();
        if (action != null)
            action.run();
    }
}
