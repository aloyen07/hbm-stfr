package fun.aloyenz.stfr.client;

/** Only the initial launch is retryable. After confirmation silence means the track ended. */
final class StfrMusicStart {

    enum Action {

        WAIT,
        CONFIRMED,
        RETRY,
        FAILED,
        FINISHED
    }

    static final int MAX_ATTEMPTS = 4;
    private int attempt = 1;
    private int ticks;
    private boolean confirmed;

    int attempt() {
        return attempt;
    }

    boolean needsProgressCheck() {
        return !confirmed && ticks >= 2;
    }

    Action tick(boolean active, boolean progressed) {
        if (confirmed)
            return active ? Action.WAIT : Action.FINISHED;
        ticks++;
        if (active && progressed) {
            confirmed = true;
            return Action.CONFIRMED;
        }
        // Allow asynchronous source creation, and a longer grace period for a preloading stream.
        if (ticks < (active ? 10 : 3))
            return Action.WAIT;
        if (attempt == MAX_ATTEMPTS)
            return Action.FAILED;
        attempt++;
        ticks = 0;
        return Action.RETRY;
    }
}
