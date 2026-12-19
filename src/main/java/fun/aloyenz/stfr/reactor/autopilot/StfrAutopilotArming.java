package fun.aloyenz.stfr.reactor.autopilot;

public final class StfrAutopilotArming {

    private StfrAutopilotArming() {
    }

    public static boolean hasBlockingWarnings(int flags) {
        return flags != 0;
    }
}
