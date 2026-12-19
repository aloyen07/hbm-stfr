package fun.aloyenz.stfr.reactor.simulation;

import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrEmergencyRules;

/** Deterministic workspace supervisor. A confirmed stop stays latched until episode reset. */
final class ProtectiveStop {

    private int locks, dryTicks, hotTicks, stressTicks;
    private double lastTemperature = Double.NaN, lastShield = Double.NaN;
    private String reason = "NONE", blocker = "NONE";
    private long requested = -1, started = -1;

    ProtectiveStop() {
    }

    ProtectiveStop(ProtectiveStop source) {
        locks = source.locks;
        dryTicks = source.dryTicks;
        hotTicks = source.hotTicks;
        stressTicks = source.stressTicks;
        lastTemperature = source.lastTemperature;
        lastShield = source.lastShield;
        reason = source.reason;
        blocker = source.blocker;
        requested = source.requested;
        started = source.started;
    }

    void locks(int mask) {
        if (mask < 0 || mask >= (1 << ControlLayout.COUNT))
            throw new IllegalArgumentException("Invalid control mask");
        locks = mask;
    }

    boolean active() {
        return requested >= 0;
    }

    void request(String cause, long tick) {
        if (active())
            return;
        reason = cause;
        requested = tick;
    }

    String status() {
        return reason + " " + blocker + " " + requested + " " + started;
    }

    boolean tick(ReactorEnvironment env, int working, boolean refueling, boolean breached) {
        var c = env.core;
        if (!active()) {
            double rise = c.caseTemperature - lastTemperature;
            lastTemperature = c.caseTemperature;
            // A hot plasma or a single warning is insufficient. Require measured deterioration.
            dryTicks = c.coolingRate <= 0 && rise > .1 && c.caseTemperature > 400 ? dryTicks + 1 : 0;
            hotTicks = c.caseTemperature >= .7 * StfrTurbineOverheat.CASE_THRESHOLD && rise > 0 ? hotTicks + 1 : 0;
            boolean degrading = c.shield < lastShield && c.shield < 90;
            stressTicks = degrading && (c.shieldStress >= 100 || env.coverage < .75) ? stressTicks + 1 : 0;
            lastShield = c.shield;
            if (hotTicks >= 20 || (rise > 0 && c.caseTemperature >= .95 * StfrTurbineOverheat.CASE_THRESHOLD))
                request("RUNAWAY", env.ticks);
            else if (dryTicks >= 60)
                request("COOLING_LOSS", env.ticks);
            else if (stressTicks >= 40 || (stressTicks >= 10 && env.coverage == 0))
                request("SHIELD_LOSS", env.ticks);
            else
                return false;
        }

        if (breached)
            blocker = "BREACH";
        else if (working < 6)
            blocker = "STABILIZERS";
        else if (refueling)
            blocker = "REFUELING";
        else if (!StfrEmergencyRules.nominalShutdownAllowed(c.shield, c.shieldStress))
            blocker = c.shield < 60 ? "SHIELD" : "STRESS";
        else {
            blocker = "NONE";
            started = env.ticks;
            return true;
        }
        if ((env.ticks - requested) % 5 == 0)
            prepare(env);
        return false;
    }

    private void approach(int[] controls, int index, int target) {
        if ((locks & (1 << index)) == 0)
            controls[index] += Math.max(-10, Math.min(10, target - controls[index]));
    }

    private void prepare(ReactorEnvironment env) {
        var c = env.core;
        int[] controls = env.controls;
        double rpm = c.rotation / 1000;
        int offset = (int) Math.round(50 + (65000 - rpm) / 100);
        approach(controls, ControlLayout.OFFSET, Math.max(-100, Math.min(100, offset)));
        approach(controls, ControlLayout.LASERS, 0);
        approach(controls, ControlLayout.VENT, 100);
        approach(controls, ControlLayout.FLOW, 100);
        approach(controls, ControlLayout.SUPPRESSION, 100);
        // Avoid collapse while waiting for an interlock to clear.
        for (int i = 0; i < 6; i++)
            if (env.locked[i] && env.amounts[i] > 0)
                approach(controls, i, c.pressure < 1300000 ? 50 : 0);
        approach(controls, ControlLayout.PERMEABILITY, c.pressure > 1650000 ? 100 : 0);
    }
}
