package fun.aloyenz.stfr.reactor.simulation;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;

final class SimulationStep {

    private SimulationStep() {
    }

    static void advance(StfrCoreSimulation core, SimulationTanks tanks, int working, int[] controls, double coverage,
            boolean breached) {
        double before = core.caseTemperature;
        core.tick(tanks, working, 0, controls[ControlLayout.SUPPRESSION], controls[ControlLayout.OFFSET],
                controls[ControlLayout.PERMEABILITY], controls[ControlLayout.LASERS], controls[ControlLayout.VENT],
                true, coverage, breached);
        StfrCorePhysics.passiveCaseCooling(core);
        tanks.loop.measure(core.caseTemperature - before, core.coolingRate);
    }

    static long generate(StfrCoreSimulation core, SimulationTanks tanks, double coverage) {
        var cfg = CompositeRegistry.current().settings;
        long raw = StfrElectrodeGeneration.power(core.electricalPower(), coverage, cfg.hePerEnergyUnit,
                cfg.maxGenerationPerTick);
        long generated = Math.min(raw, Math.max(1000000000L, cfg.onlineEnergyCapacity) - tanks.energy);
        tanks.energy += generated;
        return generated;
    }
}
