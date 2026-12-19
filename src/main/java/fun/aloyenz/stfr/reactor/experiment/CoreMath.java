package fun.aloyenz.stfr.reactor.experiment;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCompositeCore;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** A frozen composition. Only the selected component changes across a plot. */
public final class CoreMath {

    private final CompositeInventory inventory;
    private final CompositeCatalog catalog;
    public final double temperature, compression;
    public final List<Substance> components = new ArrayList<>();
    public final long tick;

    public CoreMath(CompositeInventory mixture, double temperature, double compression, long tick) {
        this.inventory = mixture.copy();
        this.temperature = temperature;
        this.compression = compression;
        this.tick = tick;
        catalog = CompositeRegistry.current();
        for (Substance substance : catalog.substances.values())
            if (amount(substance) > 0)
                components.add(substance);
        components.sort(Comparator.comparingDouble(this::amount).reversed());
    }

    public static CoreMath example() {
        CompositeInventory inv = new CompositeInventory();
        inv.set("deuterium", false, 100000);
        inv.set("helium4", false, 25000);
        return new CoreMath(inv, 30000000, 0, -1);
    }

    public double amount(Substance substance) {
        return inventory.amount(substance.id, false);
    }

    public record Point(double amount, double total, double share, double density, double contribution, double pressure,
            double capacity, double temperature) {

    }

    public Point calculate(Substance substance, double volume, double heat) {
        CompositeInventory mix = inventory.copy();
        double amount = volume * substance.muPerMb;
        mix.set(substance.id, false, amount);
        double total = mix.total(false);
        double density = StfrCompositeCore.density(mix, catalog, false);
        double capacity = Math.max(1, CompositeReactionEngine.heatCapacity(mix, catalog));
        return new Point(amount, total, total == 0 ? Double.NaN : amount / total, density,
                amount * substance.pressureWeight * StfrCoreSimulation.TERF_UNITS_PER_MB, density + compression,
                capacity, Math.max(0, temperature + heat * 10000 / capacity));
    }
}
