package fun.aloyenz.stfr.reactor.control;

import net.minecraft.nbt.NBTTagCompound;

/** Observes actual burn power; it never predicts a future reaction. */
public final class StfrIgnition {

    public enum Phase {

        IDLE,
        OBSERVING,
        FADING,
        CONFIRMED,
        FAILED
    }
    private Phase phase = Phase.IDLE;
    private int ticks, sustained, zeroTicks;
    private double peak, opacity;
    public void reset() {
        phase = Phase.IDLE;
        ticks = sustained = zeroTicks = 0;
        peak = opacity = 0;
    }

    public void start() {
        reset();
        phase = Phase.OBSERVING;
    }

    public Phase phase() {
        return phase;
    }

    public boolean pending() {
        return phase == Phase.OBSERVING || phase == Phase.FADING;
    }

    public double opacity() {
        return opacity;
    }

    public void tick(double power, int duration, double minimum, double relativeMinimum) {
        if (phase == Phase.IDLE || phase == Phase.FAILED)
            return;
        if (phase == Phase.CONFIRMED) {
            opacity = Math.min(1, opacity + .08);
            return;
        }
        if (phase == Phase.FADING) {
            opacity = Math.max(0, opacity - .08);
            if (opacity == 0 && ++zeroTicks >= 5)
                phase = Phase.FAILED;
            return;
        }
        ticks++;
        power = Double.isFinite(power) ? Math.max(0, power) : 0;
        peak = Math.max(peak, power);
        boolean burning = power > 0 && power >= minimum;
        sustained = burning ? sustained + 1 : 0;
        // A falling burn remains a burn. Relative power controls visibility, not ignition acceptance.
        double target = burning ? Math.min(1, Math.max(relativeMinimum, power / Math.max(minimum, peak))) : 0;
        opacity += Math.max(-.08, Math.min(.16, target - opacity));
        if (ticks >= duration) {
            if (burning)
                phase = Phase.CONFIRMED;
            else
                phase = opacity > 0 ? Phase.FADING : Phase.FAILED;
        }
    }

    public NBTTagCompound write() {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("phase", phase.name());
        t.setInteger("ticks", ticks);
        t.setInteger("zeroTicks", zeroTicks);
        t.setInteger("sustained", sustained);
        t.setDouble("peak", peak);
        t.setDouble("opacity", opacity);
        return t;
    }

    public void read(NBTTagCompound t) {
        reset();
        try {
            phase = Phase.valueOf(t.getString("phase"));
        } catch (IllegalArgumentException ignored) {
        }
        zeroTicks = Math.max(0, t.getInteger("zeroTicks"));
        ticks = Math.max(0, t.getInteger("ticks"));
        sustained = Math.max(0, t.getInteger("sustained"));
        peak = Double.isFinite(t.getDouble("peak")) ? Math.max(0, t.getDouble("peak")) : 0;
        opacity = Double.isFinite(t.getDouble("opacity")) ? Math.max(0, Math.min(1, t.getDouble("opacity"))) : 0;
    }
}
