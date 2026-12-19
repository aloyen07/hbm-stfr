package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.*;

import java.util.Arrays;

import fun.aloyenz.stfr.StfrConfig;

final class StfrCoreLifecycle {

    private StfrCoreLifecycle() {
    }

    static void ignite(StfrCoreSimulation core) {
        core.coreExists = true;
    }

    static void simulateOnline(StfrCoreSimulation core) {
        deactivate(core);
        core.inject(Fuel.DEUTERIUM, 150_000D);
        core.coreTemperature = CORE_TEMP_NOMINAL;
        core.caseTemperature = 300D;
        core.rotation = 120_000_000D;
        core.mssr = 48D;
        restabilize(core);
    }

    static void simulationPreset(StfrCoreSimulation core) {
        simulateOnline(core);
        core.rotation = StfrConfig.simulatedCoreRotation;
        core.mssr = StfrConfig.simulatedMssr;
        core.coreTemperature = StfrConfig.simulatedCoreTemperature;
    }

    static void restabilize(StfrCoreSimulation core) {
        core.coreExists = true;
        core.shield = 100;
        core.capacitor = MAX_CAPACITOR;
        core.shieldStress = core.pressureStress = core.spinStress = core.rigidityStress = 0;
    }

    static void failureHeat(StfrCoreSimulation core) {
        core.caseTemperature = 1015D;
    }

    static void beginStartup(StfrCoreSimulation core) {
        StfrCompositeCore.enable(core);
        core.coreExists = false;
        core.coreTemperature = 0;
        core.pressure = 0;
        core.shield = 0;
    }

    static void startupShieldTick(StfrCoreSimulation core) {
        core.shield = Math.min(100D, core.shield + 1D);
    }

    static void deactivate(StfrCoreSimulation core) {
        core.compositeState.clear();
        core.fuel = Fuel.NONE;
        core.coreFuel = core.coreHelium4 = core.caseFuel = core.caseHelium4 = 0;
        Arrays.fill(core.coreAmounts, 0);
        Arrays.fill(core.caseAmounts, 0);
        forceOffline(core);
    }

    static void startupLaserClick(StfrCoreSimulation core) {
        core.coreTemperature += 1_111_232D;
    }

    static void forceOffline(StfrCoreSimulation core) {
        core.coreExists = false;
        core.coreTemperature = core.pressure = core.rotation = 0;
        core.reactionPower = core.reactionRate = core.heatTransferRate = core.coolingRate = core.radiation = 0;
        core.steamProduced = 0;
        core.mssr = core.pressureStress = core.spinStress = core.rigidityStress = core.shieldStress = 0;
        core.steamBlocked = false;
    }

    static void discardUnignited(StfrCoreSimulation core) {
        if (core.coreExists)
            return;
        deactivate(core);
    }
}
