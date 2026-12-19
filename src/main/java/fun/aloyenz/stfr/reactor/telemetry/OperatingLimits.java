package fun.aloyenz.stfr.reactor.telemetry;

import fun.aloyenz.stfr.reactor.StfrReactor.Severity;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Pure warning thresholds and hysteresis shared by the operator panel and simulator. */
public final class OperatingLimits {

    private OperatingLimits() {
    }
    public interface Sink {

        void warn(int bit, boolean trigger, boolean clear, String event, Severity severity);
    }

    public static void evaluate(StfrCoreSimulation core, int coolant, long fuelRemaining, int range, Sink sink) {
        double rpm = Math.abs(core.rotation()) / 1000D;
        sink.warn(0, rpm <= 81_000, rpm >= 82_000, "warn.spin_low", Severity.NOTICE);
        sink.warn(1, rpm >= 150_000, rpm <= 149_500, "warn.spin_high", Severity.NOTICE);
        sink.warn(2, fuelRemaining <= 6_000, fuelRemaining >= 6_001, "warn.fuel_low", Severity.NOTICE);
        sink.warn(3, fuelRemaining <= 3_000, fuelRemaining >= 3_001, "warn.fuel_critical", Severity.WARNING);
        sink.warn(4, range == -1,
                range != -1 && (core.compositePhysics()
                        || core.coreTemperature() >= StfrCoreSimulation.CORE_TEMP_SAFE_MIN + 25_000D),
                "warn.temp_low", Severity.WARNING);
        sink.warn(5, range == 1,
                range != 1 && (core.compositePhysics()
                        || core.coreTemperature() <= StfrCoreSimulation.CORE_TEMP_SAFE_MAX - 25_000D),
                "warn.temp_high", Severity.WARNING);
        sink.warn(6, coolant <= 2_500_000, coolant >= 2_500_000, "warn.coolant_low", Severity.WARNING);
        sink.warn(7, coolant <= 200_000, coolant >= 200_000, "warn.coolant_critical", Severity.CRITICAL);
        sink.warn(8, core.pressure() <= 1_000_000, core.pressure() >= 1_100_000, "warn.pressure_critical",
                Severity.CRITICAL);
        sink.warn(9, core.pressure() <= 150_000, core.pressure() >= 155_000, "warn.pressure_low", Severity.NOTICE);
        sink.warn(10, core.pressure() >= 5_000_000, core.pressure() <= 4_950_000, "warn.pressure_high",
                Severity.NOTICE);
        sink.warn(11, core.casePressure() >= 70_000, core.casePressure() <= 65_000, "warn.case_pressure_high",
                Severity.WARNING);
        sink.warn(12, core.casePressure() >= 80_000, core.casePressure() <= 75_000, "warn.case_pressure_critical",
                Severity.CRITICAL);
        sink.warn(13, core.shieldStress() >= 85, core.shieldStress() <= 83, "warn.shield_stress_high", Severity.NOTICE);
        sink.warn(14, core.shieldStress() >= 100, core.shieldStress() <= 98, "warn.shield_stress_critical",
                Severity.WARNING);
        sink.warn(15, core.shield() <= 75, core.shield() >= 77, "warn.shield_75", Severity.WARNING);
        sink.warn(16, core.shield() <= 50, core.shield() >= 52, "warn.shield_50", Severity.WARNING);
        sink.warn(17, core.shield() <= 25, core.shield() >= 27, "warn.shield_25", Severity.WARNING);
        sink.warn(18, core.shield() <= 0, core.shield() >= 2, "warn.shield_critical", Severity.CRITICAL);
        sink.warn(19, core.caseTemperature() >= 950, core.caseTemperature() <= 940, "warn.case_temp_high",
                Severity.WARNING);
        sink.warn(20, core.caseTemperature() >= 1010, core.caseTemperature() <= 1000, "warn.case_temp_critical",
                Severity.CRITICAL);
        sink.warn(21, core.steamBlocked(), !core.steamBlocked(), "warn.steam_blocked", Severity.NOTICE);
    }
}
