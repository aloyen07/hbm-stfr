package fun.aloyenz.stfr.reactor.telemetry;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Reaction;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

public record ThermalCurve(double[] values, double maximum, double best, double peak, double current, double constant) {

    private static final int SAMPLES = 257;

    public static int classify(double maximum, double current, double peak, double temperature, boolean warning) {
        if (maximum <= 0)
            return 2;
        if (current / maximum >= (warning ? .82 : .80))
            return 0;
        return temperature < peak ? -1 : 1;
    }

    public static ThermalCurve compute(CompositeInventory inventory, CompositeCatalog catalog, double temperature,
            double factor, double suppression, double field, double previousPeak) {
        Set<String> thermal = new HashSet<>();
        double maximum = StfrCoreSimulation.CORE_TEMP_NOMINAL * 2;
        for (Reaction reaction : catalog.reactions) {
            if (!reaction.enabled || reaction.policy.equals("annihilation")
                    || reaction.temperature.curve.equals("none"))
                continue;
            boolean present = true;
            for (String id : reaction.reactants.keySet())
                if (inventory.amount(id, false) <= 0)
                    present = false;
            if (!present)
                continue;
            thermal.add(reaction.id);
            double tail = reaction.temperature.curve.equals("legacy")
                    ? 2.1
                    : Math.max(reaction.temperature.minimumTheta,
                            reaction.temperature.peakTheta * Math.exp(3.5 * reaction.temperature.width));
            maximum = Math.max(maximum, StfrCoreSimulation.CORE_TEMP_NOMINAL * tail);
        }
        // The temperature axis depends on the available channels, never on the moving cursor.
        double[] values = new double[SAMPLES];
        double best = 0, peak = 0;
        for (int i = 0; i < SAMPLES; i++) {
            double t = maximum * i / (SAMPLES - 1);
            values[i] = power(inventory, catalog, thermal, t, factor, suppression, field);
            if (values[i] > best) {
                best = values[i];
                peak = t;
            }
        }
        // Refine the highest sampled peak rather than snapping the marker to sample spacing.
        if (best > 0) {
            double span = maximum / (SAMPLES - 1), lo = Math.max(0, peak - span), hi = Math.min(maximum, peak + span);
            for (int i = 0; i < 12; i++) {
                double a = lo + (hi - lo) / 3, b = hi - (hi - lo) / 3;
                if (power(inventory, catalog, thermal, a, factor, suppression, field) < power(inventory, catalog,
                        thermal, b, factor, suppression, field))
                    lo = a;
                else
                    hi = b;
            }
            double refined = (lo + hi) / 2,
                    refinedPower = power(inventory, catalog, thermal, refined, factor, suppression, field);
            if (refinedPower >= best) {
                peak = refined;
                best = refinedPower;
            }
            for (Reaction reaction : catalog.reactions)
                if (thermal.contains(reaction.id)) {
                    double ideal = StfrCoreSimulation.CORE_TEMP_NOMINAL
                            * (reaction.model.equals("legacy_terf_dd") ? 1 : reaction.temperature.peakTheta);
                    double idealPower = power(inventory, catalog, thermal, ideal, factor, suppression, field);
                    if (Math.abs(ideal - peak) <= 3 * span && idealPower >= best * (1 - 1E-12)) {
                        peak = ideal;
                        best = Math.max(best, idealPower);
                    }
                }
            if (previousPeak > 0 && previousPeak <= maximum
                    && power(inventory, catalog, thermal, previousPeak, factor, suppression, field) >= best * .995)
                peak = previousPeak;
        }
        CompositeInventory current = CompositeReactionEngine.preview(inventory, catalog, temperature, factor,
                suppression, field);
        double currentPower = 0, constant = 0;
        for (Map.Entry<String, Double> entry : current.reactionEnergy.entrySet()) {
            if (thermal.contains(entry.getKey()))
                currentPower += entry.getValue();
            else
                constant += entry.getValue();
        }
        return new ThermalCurve(values, maximum, best, peak, currentPower, constant);
    }

    private static double power(CompositeInventory inv, CompositeCatalog catalog, Set<String> thermal,
            double temperature, double factor, double suppression, double field) {
        CompositeInventory result = CompositeReactionEngine.preview(inv, catalog, temperature, factor, suppression,
                field);
        double total = 0;
        for (String id : thermal)
            total += result.reactionEnergy.getOrDefault(id, 0D);
        return total;
    }
}
