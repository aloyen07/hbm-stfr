package fun.aloyenz.stfr.reactor;

import static fun.aloyenz.stfr.reactor.StfrAnnouncementController.*;

import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.World;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.StfrReactor.Severity;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.states.StfrSectionState;
import fun.aloyenz.stfr.reactor.telemetry.OperatingLimits;
import fun.aloyenz.stfr.reactor.telemetry.StfrReactionCurve;
import fun.aloyenz.stfr.sound.STFRSounds;

/** Operating warning thresholds and alarm cadence. */
public final class StfrOperatingWarnings {

    private StfrOperatingWarnings() {
    }

    static void checkOperatingWarnings(StfrReactor r, World world) {
        int coolant = r.resources.water().getFill();
        // Boiling and an empty tank alone are not evidence of a broken line.
        int accounted = r.resources.takeWaterUsage();
        r.coolantIntakeLeaking = r.sealFailures() > 0
                || r.previousCoolant >= 0 && r.previousCoolant - coolant > accounted;
        r.previousCoolant = coolant;
        StfrAnnouncementController.warn(r, world, 25, r.coolantIntakeLeaking, !r.coolantIntakeLeaking,
                "operation.coolant_leak", Severity.WARNING);
        boolean groundingFault = r.componentStatuses.values().stream().anyMatch(s -> !s.grounded());
        boolean shieldingFault = r.componentStatuses.values().stream().anyMatch(s -> !s.shieldIntact());
        StfrAnnouncementController.warn(r, world, 26, groundingFault, !groundingFault, "operation.grounding_fault",
                Severity.NOTICE);
        StfrAnnouncementController.warn(r, world, 27, shieldingFault, !shieldingFault,
                "operation.radiation_shield_fault", Severity.WARNING);
        StfrReactionCurve.Range range = r.temperatureRange();
        OperatingLimits.evaluate(r.core, coolant, r.fuelRemaining,
                range == StfrReactionCurve.Range.LOW ? -1 : range == StfrReactionCurve.Range.HIGH ? 1 : 0,
                (bit, trigger, clear, event, severity) -> warn(r, world, bit, trigger, clear, event, severity));
        int functionalSections = 6 - StfrSectionState.damaged(r.structuralMask);
        StfrAnnouncementController.warn(r, world, 22, functionalSections == 0, functionalSections > 0,
                "warn.turbines_lost", Severity.NOTICE);
        StfrAnnouncementController.warn(r, world, 23, functionalSections > 0 && functionalSections < 6,
                functionalSections == 0 || functionalSections == 6, "warn.turbines_damaged", Severity.NOTICE);
        boolean breached = !r.caseIntact(world);
        StfrAnnouncementController.warn(r, world, 24, breached, !breached, "warn.case_breach", Severity.WARNING);
        StfrAnnouncementController.warn(r, world, 28, r.digammaActive && r.poloniumMb() > StfrConfig.safeCorePoloniumMb,
                !r.digammaActive || r.poloniumMb() <= StfrConfig.safeCorePoloniumMb, "warn.polonium_core_high",
                Severity.WARNING);
        StfrAnnouncementController.warn(r, world, 29, r.digammaActive && r.yaroniteMb() > StfrConfig.safeCoreYaroniteMb,
                !r.digammaActive || r.yaroniteMb() <= StfrConfig.safeCoreYaroniteMb, "warn.yaronite_core_high",
                Severity.WARNING);
        r.warningsInitialized = true;
    }

    static void warn(StfrReactor r, World world, int bit, boolean trigger, boolean clear, String event,
            Severity severity) {
        int mask = 1 << bit;
        if (trigger && (r.warningFlags & mask) == 0) {
            if (r.warningsInitialized || severity == Severity.CRITICAL)
                StfrAnnouncementController.announce(r, world, event, severity, null);
            r.warningFlags |= mask;
        } else if (clear)
            r.warningFlags &= ~mask;
    }

    public interface Alarm {

        void play(SoundEvent sound, SoundCategory category, float volume, float pitch);
    }

    private static void tickThermalAlarms(Alarm alarm, long tick, boolean hotCore, boolean highPressure,
            boolean hotTurbines) {
        if (hotCore && StfrReactor.phase(tick + 7, 24, 2, 6, 10, 14))
            alarm.play(SoundEvents.BLOCK_NOTE_PLING, SoundCategory.RECORDS, 1F, 2F);
        // Original alarm_high_pressure_tick: (uptime + 5) % 24 at 2/6/10/14.
        if (highPressure && StfrReactor.phase(tick + 5, 24, 2, 6, 10, 14))
            alarm.play(STFRSounds.NOTE_BIT, SoundCategory.RECORDS, 1F, 2F);
        if (hotTurbines && tick % 8 == 0) {
            alarm.play(STFRSounds.ALARM_2, SoundCategory.AMBIENT, .4F, 1.3F);
            alarm.play(STFRSounds.ALARM_2, SoundCategory.AMBIENT, .4F, 1.51F);
        }
    }

    static void tickOperatingAlarms(StfrReactor r, World world) {
        Alarm alarm = (sound, category, volume, pitch) -> StfrAnnouncementController.playAlarm(r, world, sound,
                category, volume, pitch);
        if (r.runState == RunState.ONLINE)
            r.productAlarm.tick(r, world);
        if (r.runState == RunState.TURBINE_OVERHEAT) {
            // Emergency scenes suspend the normal core simulation. Keep the same alarm clocks.
            tickThermalAlarms(alarm, r.uptimeTicks, true, true, r.stateTicks < StfrTurbineOverheat.LOCKOUT);
            return;
        }
        if (!r.core.exists())
            return;
        boolean structureFault = r.wrongBlocks > 0 || r.blockedChamberAir > 0 || r.missingPorts > 0
                || r.workingTurbines < 6 || r.sealFailures() > 0;
        StfrReactionCurve.Range range = r.temperatureRange();
        operating(alarm, r.uptimeTicks, r.core, r.runState == RunState.ONLINE,
                range == StfrReactionCurve.Range.LOW ? -1 : range == StfrReactionCurve.Range.HIGH ? 1 : 0,
                r.fuelRemaining, structureFault);
    }

    public static void operating(Alarm alarm, long tick, StfrCoreSimulation core, boolean online, int range,
            long fuelRemaining, boolean structureFault) {
        double rpm = Math.abs(core.rotation()) / 1000D;
        if (online && rpm <= 81_000 && tick % 24 == 20)
            for (int i = 0; i < 3; i++)
                alarm.play(STFRSounds.NOTE_GUITAR, SoundCategory.RECORDS, 1F, 0F);
        if (rpm >= 150_000 && StfrReactor.phase(tick + 9, 24, 2, 6, 10, 14))
            alarm.play(SoundEvents.BLOCK_NOTE_HARP, SoundCategory.RECORDS, 1F, 2F);
        if (core.shieldStress() >= 85 && StfrReactor.phase(tick, 24, 2, 6, 10, 14))
            alarm.play(STFRSounds.NOTE_GUITAR, SoundCategory.RECORDS, 1F, 2F);
        tickThermalAlarms(alarm, tick, range == 1, core.pressure() >= 5_000_000, core.caseTemperature() >= 1010);
        if (online && range == -1 && StfrReactor.phase(tick + 7, 80, 0, 20, 40))
            alarm.play(STFRSounds.ALARM_3, SoundCategory.AMBIENT, 8F, 0.9F);
        if (core.casePressure() >= 70_000 && (tick % 20 == 2 || tick % 20 == 8)) {
            alarm.play(STFRSounds.ALARM_3, SoundCategory.RECORDS, 1F, 2F);
            alarm.play(STFRSounds.ALARM_3, SoundCategory.RECORDS, 1F, 1.97F);
        }
        if (core.shieldStress() >= 100 && core.shield() <= 95 && tick % 40 == 0)
            alarm.play(STFRSounds.ALARM, SoundCategory.RECORDS, 8F, 1F);
        if (online && fuelRemaining <= 3_000 && (tick + 20) % 50 == 0) {
            alarm.play(STFRSounds.ALARM_BEEP, SoundCategory.RECORDS, 8F, .61F);
            alarm.play(STFRSounds.ALARM_BEEP, SoundCategory.RECORDS, 8F, .60F);
        }
        if (online && structureFault && StfrReactor.phase(tick + 13, 24, 2, 6, 10, 14)) {
            alarm.play(SoundEvents.BLOCK_NOTE_PLING, SoundCategory.RECORDS, 1F, 1.8F);
            alarm.play(SoundEvents.BLOCK_NOTE_PLING, SoundCategory.RECORDS, 1F, 1.81F);
        }
        if (core.shieldStress() >= 100 && tick % 80 == 0)
            alarm.play(STFRSounds.TENSION, SoundCategory.AMBIENT, 4F, .7F);
    }
}
