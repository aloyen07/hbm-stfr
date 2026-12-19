package fun.aloyenz.stfr.reactor.control;

public final class ControlMath {

    private ControlMath() {
    }

    public static int approachDelta(int current, int target, int step) {
        return target > current
                ? Math.min(step, target - current)
                : target < current ? -Math.min(step, current - target) : 0;
    }
}
