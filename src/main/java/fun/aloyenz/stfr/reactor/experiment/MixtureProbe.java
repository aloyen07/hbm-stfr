package fun.aloyenz.stfr.reactor.experiment;

import java.util.Map;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Isothermal one-tick trials, with the original field and reaction controls. */
public final class MixtureProbe {

    private final CompositeCatalog catalog;
    private final double factor, control, field, extraction;
    public final Map<String, Double> original;
    public final double total;

    public MixtureProbe(CompositeInventory inventory, CompositeCatalog catalog, double factor, double control,
            double field, double extraction) {
        original = inventory.copy().amounts(false);
        total = inventory.total(false);
        this.catalog = catalog;
        this.factor = factor;
        this.control = control;
        this.field = field;
        this.extraction = extraction;
    }
    public record Sample(double power, double consumption, double heat, double dt, double he3) {

    }
    public Sample sample(Map<String, Double> parts, double theta) {
        return sample(parts, theta, 1);
    }

    public Sample sample(Map<String, Double> parts, double theta, double load) {
        double sum = parts.values().stream().mapToDouble(Double::doubleValue).sum();
        if (sum <= 0)
            return new Sample(0, 0, 0, 0, 0);
        var inv = new CompositeInventory();
        parts.forEach((id, n) -> inv.set(id, false, total * load * (n / sum)));
        var result = CompositeReactionEngine.tick(inv, catalog, theta * StfrCoreSimulation.CORE_TEMP_NOMINAL, factor,
                control, field, extraction);
        return new Sample(result.releasedEnergy,
                inv.consumption.values().stream().mapToDouble(Double::doubleValue).sum(),
                result.coreHeat + result.caseHeat, inv.reactionExtents.getOrDefault("dt_fusion", 0D),
                inv.reactionExtents.getOrDefault("d_he3", 0D));
    }
}
