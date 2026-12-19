package fun.aloyenz.stfr.reactor;

import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrResourceNetwork;
import fun.aloyenz.stfr.reactor.world.StfrAdvancements;
import fun.aloyenz.stfr.sound.StfrFailureSounds;

final class StfrReactorTransitions {

    private StfrReactorTransitions() {
    }

    static void enter(StfrReactor reactor, RunState next) {
        reactor.runState = next;
        if (next != RunState.ONLINE) {
            reactor.autopilotActive = false;
            reactor.clearAutopilotLease();
        }
        reactor.stateTicks = 0;
        if (next == RunState.STARTUP_CONFIRMED) {
            reactor.ignition.reset();
            reactor.rotorAngleUnits = 0;
            reactor.rotorVelocity = 0;
            reactor.startupPowerShortage = 0;
        }
        if (next == RunState.OFFLINE || next == RunState.STARTUP)
            reactor.rotorVelocity = 0;
        if (next == RunState.SHUTDOWN)
            reactor.shutdownCompletionAnnounced = false;
        if (next == RunState.STARTUP)
            reactor.dirtyShutdown = false;
        if (next == RunState.STARTUP_FAILURE)
            reactor.resources.setFailure(true);
        else
            reactor.resources.setOnline(next == RunState.ONLINE || next.emergency(),
                    reactor.core.compositePhysics()
                            ? CompositeRegistry.current().settings.onlineEnergyCapacity
                            : StfrResourceNetwork.ONLINE_ENERGY_CAPACITY);
        if (next == RunState.ONLINE)
            reactor.warningsInitialized = false;
    }

    static void detonateTurbineOverheat(StfrReactor reactor, World world) {
        if (reactor.runState != RunState.TURBINE_OVERHEAT)
            return;
        StfrAnnouncementController.alarmSources(reactor, world);
        if (reactor.alarmMainframe != null)
            world.playSound(null, reactor.alarmMainframe, StfrFailureSounds.get("alarms.systemoverheat"),
                    SoundCategory.BLOCKS, 4F, 1F);
        StfrAdvancements.grant(world, reactor.center, "turbine_overheat_detonation");
        enter(reactor, RunState.DETONATION);
        reactor.announcedState = reactor.runState;
        StfrReactorStatus.prepareDestruction(reactor, world);
        reactor.failure.detonate(world, true);
        reactor.core.deactivate();
    }

    static void emergencyEnter(StfrReactor reactor, World world, RunState next) {
        enter(reactor, next);
        reactor.announcedState = next;
        if (next == RunState.MELTDOWN)
            reactor.failure.meltdown(world);
        if (next == RunState.DETONATION) {
            StfrReactorStatus.prepareDestruction(reactor, world);
            reactor.failure.detonate(world);
            reactor.core.deactivate();
        }
    }
}
