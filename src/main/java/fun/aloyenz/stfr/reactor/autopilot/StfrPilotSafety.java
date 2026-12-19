package fun.aloyenz.stfr.reactor.autopilot;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** One sample per server tick. The controller owns this state only while ONLINE. */
public final class StfrPilotSafety {

    public enum Danger {

        NONE,
        HEAT,
        SHIELD,
        SECTION,
        PRESSURE
    }
    public enum Stop {

        NONE,
        MANUAL,
        RESOURCES,
        PANIC
    }
    private static final int DELAY = 100, BEEP_PERIOD = 23;
    private Danger danger = Danger.NONE;
    private Stop stop = Stop.NONE;
    public Stop stop() {
        return stop;
    }
    private long since = -1, stoppingSince = -1;
    private boolean blocked;
    Danger danger() {
        return danger;
    }

    long since() {
        return since;
    }

    boolean startsUnloading(long tick) {
        return since >= 0 && tick == stoppingSince;
    }

    boolean shouldAnnounceBlocked(long tick) {
        if (blocked || tick - stoppingSince < 600)
            return false;
        blocked = true;
        return true;
    }

    private int normalTicks, blockedSteam;
    private final long[] lastAnnouncement = new long[Stop.values().length];

    public boolean announceTransition(long tick) {
        int key = stop.ordinal();
        if (lastAnnouncement[key] > tick)
            return false;
        lastAnnouncement[key] = tick + 200;
        return true;
    }
    private double lastCase, lastShield, lastPressure;
    private boolean sampled;
    private double heatTrend, shieldTrend, pressureTrend;

    public Danger assess(StfrCoreSimulation core, int working) {
        if (sampled) {
            heatTrend = .95 * heatTrend + .05 * (core.caseTemperature() - lastCase);
            shieldTrend = .95 * shieldTrend + .05 * (core.shield() - lastShield);
            pressureTrend = .95 * pressureTrend + .05 * (core.pressure() - lastPressure);
        }
        sampled = true;
        lastCase = core.caseTemperature();
        lastShield = core.shield();
        lastPressure = core.pressure();
        if (lastCase >= 1000 || lastCase >= 900 && lastCase + 160 * heatTrend >= 1010)
            return Danger.HEAT;
        if (lastShield <= 25 || lastShield < 80 && lastShield + 200 * shieldTrend <= 55
                || lastShield < 65 && core.shieldStress() >= 100)
            return Danger.SHIELD;
        if (working < 6 && (core.shieldStress() >= 100 || lastCase > 950 || lastShield < 70))
            return Danger.SECTION;
        if (lastPressure < 1000000 && lastPressure + 120 * pressureTrend < 900000
                || lastPressure > 5000000 && core.shieldStress() >= 100 && pressureTrend > 0)
            return Danger.PRESSURE;
        return Danger.NONE;
    }

    boolean resources(StfrReactor r, long threshold) {
        return resources(r.fuelRemaining(), threshold, r.resources().waterAmount(), r.core().steamBlocked(),
                r.core().caseTemperature());
    }

    public boolean resources(long fuel, long threshold, int water, boolean steamBlocked, double temperature) {
        blockedSteam = steamBlocked ? Math.min(200, blockedSteam + 1) : 0;
        return fuel <= threshold || water <= 200000 || blockedSteam >= 200 && temperature >= 900;
    }

    public void update(long now, boolean enabled, boolean manual, boolean resources, Danger risk) {
        if (!enabled || manual || risk == Danger.NONE) {
            since = -1;
            danger = Danger.NONE;
        } else {
            if (since < 0)
                since = now;
            danger = risk;
        }
        Stop next = manual ? Stop.MANUAL : since >= 0 ? Stop.PANIC : resources ? Stop.RESOURCES : Stop.NONE;
        if (next != stop) {
            stop = next;
            stoppingSince = next == Stop.PANIC ? since + DELAY : next == Stop.NONE ? -1 : now;
            blocked = false;
        }
    }

    public boolean unloading(long now) {
        return stoppingSince >= 0 && now >= stoppingSince;
    }

    public boolean beep(long now) {
        return since >= 0 && (now - since) % BEEP_PERIOD == 0;
    }

    public boolean stable(boolean clear) {
        normalTicks = clear ? Math.min(200, normalTicks + 1) : 0;
        return normalTicks == 200;
    }
}
