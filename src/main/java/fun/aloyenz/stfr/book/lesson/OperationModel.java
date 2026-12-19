package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Independent teaching examples, never connected to a running reactor. */
final class OperationModel {

    private OperationModel() {
    }

    static double peakFraction(double million) {
        return StfrCoreSimulation.reactivity(million * 1_000_000) / .2;
    }

    // Fixed temperature and composition during the slider exercise.
    static int heat(int fuel, int suppression) {
        return Math.round(fuel * (100 - suppression) / 100f);
    }

    static int pressure(int fuel, int permeability) {
        return Math.max(0, 3000 + 50 * (fuel - 50) - 50 * (permeability - 50));
    }

    // One tick, D-D alone, peak temperature, 90% suppression, full electrode coverage.
    static long direct(CompositeCatalog catalog) {
        CompositeInventory sample = new CompositeInventory();
        sample.set("deuterium", false, 1000);
        double efficiency = catalog.settings.electricalEfficiency;
        var result = CompositeReactionEngine.tick(sample, catalog, StfrCoreSimulation.CORE_TEMP_NOMINAL, 1, .1, 1,
                efficiency);
        return (long) Math.min(catalog.settings.maxGenerationPerTick,
                (result.coreHeat + result.caseHeat) * efficiency * catalog.settings.hePerEnergyUnit);
    }
}
