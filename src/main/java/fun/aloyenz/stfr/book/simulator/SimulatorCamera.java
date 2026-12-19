package fun.aloyenz.stfr.book.simulator;

final class SimulatorCamera {

    private float yaw, pitch, zoom;
    private int cut;

    SimulatorCamera() {
        reset();
    }

    void reset() {
        set(32, 20, 3.25f);
    }

    void set(float yaw, float pitch, float zoom) {
        rotate(yaw, pitch);
        this.zoom = zoom;
    }

    void rotate(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = Math.max(-90, Math.min(90, pitch));
    }

    void scroll(int wheel) {
        zoom = Math.max(2, Math.min(16, zoom * (wheel > 0 ? 1.12f : .89f)));
    }

    void nextCut() {
        cut = (cut + 1) % 3;
    }

    void setCut(int cut) {
        this.cut = cut;
    }

    float yaw() {
        return yaw;
    }

    float pitch() {
        return pitch;
    }

    float zoom() {
        return zoom;
    }

    int cut() {
        return cut;
    }
}
