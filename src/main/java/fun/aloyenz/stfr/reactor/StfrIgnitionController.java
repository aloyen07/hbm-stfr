package fun.aloyenz.stfr.reactor;

import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;

import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.StfrReactor.Severity;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.StfrIgnition;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.sound.STFRSounds;

public final class StfrIgnitionController {

    private StfrIgnitionController() {
    }

    static void observe(StfrReactor r, World world) {
        if (!r.core.compositePhysics() || r.runState != RunState.STARTUP_CONFIRMED || r.stateTicks < 860)
            return;
        if (r.ignition.phase() == StfrIgnition.Phase.IDLE)
            r.ignition.start();
        if (!failureReason(r.core, r.workingStabilizers()).isEmpty()) {
            r.enter(RunState.STARTUP_FAILURE);
            r.failure.startup(world, "STARTUP_IGNITION_LIMIT");
            r.announcedState = r.runState;
            return;
        }
        if (r.stateTicks == 860)
            LogManager.getLogger("STFR").info("Ignition observation at {}: core={}, casing={}", r.center,
                    r.core.contents(false), r.core.contents(true));
        StfrIgnition.Phase before = r.ignition.phase();
        CompositeCatalog c = CompositeRegistry.current();
        double power = burnPower(r.core, c);
        r.ignition.tick(power, c.settings.ignitionObservationTicks, c.settings.ignitionMinimumPower,
                c.settings.ignitionRelativeMinimum);
        if (before == StfrIgnition.Phase.OBSERVING && r.ignition.phase() != before)
            LogManager.getLogger("STFR").info("Ignition result at {}: phase={}, power={} U/t, temperature={}, core={}",
                    r.center, r.ignition.phase(), power, r.core.coreTemperature(), r.core.contents(false));
        if (before != StfrIgnition.Phase.CONFIRMED && r.ignition.phase() == StfrIgnition.Phase.CONFIRMED)
            StfrAnnouncementController.announce(r, world, "start.ignition", Severity.NOTICE, STFRSounds.START_IGNITION);
        if (r.ignition.phase() != StfrIgnition.Phase.FAILED)
            return;
        r.core.forceOffline();
        r.keyOn = false;
        StfrStartupSequence.stopFailedIgnitionSounds(r, world);
        r.enter(RunState.SHUTDOWN);
        StfrAnnouncementController.announce(r, world, "start.ignition_failed", Severity.WARNING, null);
    }

    public static double burnPower(StfrCoreSimulation core, CompositeCatalog catalog) {
        double power = 0;
        for (CompositeCatalog.Reaction reaction : catalog.reactions)
            if (!reaction.policy.equals("annihilation") && !reaction.reactants.containsKey("neutron"))
                power += core.composite().reactionEnergy.getOrDefault(reaction.id, 0D);
        return power;
    }

    public static String failureReason(StfrCoreSimulation core, int stabilizers) {
        if (stabilizers == 0)
            return "NO_STABILIZERS";
        if (core.shield() <= 0)
            return "CONTAINMENT_LOST";
        if (core.caseTemperature() >= 1010)
            return "CASE_OVERHEATED";
        if (core.pressure() >= 5_000_000)
            return "PRESSURE_LIMIT";
        return "";
    }
}
