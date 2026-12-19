package fun.aloyenz.stfr.reactor.simulation;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

/** Adapter between the preserved TERF machinery and the extensible substance inventory. */
public final class StfrCompositeCore {

    private static final double CASE_HEAT_PER_ENERGY = .0001D;
    private static final double ANNIHILATION_CASE_HEAT_PER_ENERGY = CASE_HEAT_PER_ENERGY * .1D;

    private StfrCompositeCore() {
    }

    public static String id(Fuel fuel) {
        return fuel.name().toLowerCase(Locale.ROOT);
    }

    static Fuel fuel(String id) {
        try {
            return Fuel.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Fuel.NONE;
        }
    }

    static void enable(StfrCoreSimulation c) {
        if (c.compositePhysics)
            return;
        for (Fuel fuel : Fuel.values())
            if (fuel != Fuel.NONE) {
                c.compositeState.set(id(fuel), false, c.coreAmounts[fuel.ordinal()]);
                c.compositeState.set(id(fuel), true, c.caseAmounts[fuel.ordinal()]);
            }
        c.compositeState.set("helium4", false, c.coreHelium4);
        c.compositeState.set("helium4", true, c.caseHelium4);
        c.compositePhysics = true;
        c.upgradePending = false;
        sync(c);
    }

    static Map<String, Double> contents(StfrCoreSimulation c, boolean inCase) {
        Map<String, Double> result = new LinkedHashMap<>(c.compositeState.amounts(inCase));
        if (!c.compositePhysics) {
            for (Fuel fuel : Fuel.values())
                if (fuel != Fuel.NONE) {
                    double amount = (inCase ? c.caseAmounts : c.coreAmounts)[fuel.ordinal()];
                    if (amount > 0)
                        result.put(id(fuel), amount);
                }
            double helium = inCase ? c.caseHelium4 : c.coreHelium4;
            if (helium > 0)
                result.put("helium4", helium);
        }
        return Collections.unmodifiableMap(result);
    }

    static double amount(StfrCoreSimulation c, String id, boolean inCase) {
        if (c.compositePhysics)
            return c.compositeState.amount(id, inCase);
        if (id.equals("helium4"))
            return inCase ? c.caseHelium4 : c.coreHelium4;
        Fuel fuel = fuel(id);
        return fuel == Fuel.NONE
                ? c.compositeState.amount(id, inCase)
                : (inCase ? c.caseAmounts : c.coreAmounts)[fuel.ordinal()];
    }

    static void inject(StfrCoreSimulation c, String id, double amount) {
        if (id == null || !Double.isFinite(amount) || amount <= 0)
            return;
        if (c.compositePhysics) {
            c.compositeState.add(id, false, amount);
            sync(c);
        } else {
            Fuel fuel = fuel(id);
            if (fuel != Fuel.NONE)
                c.inject(fuel, amount);
            else
                c.compositeState.add(id, false, amount);
        }
    }

    static void sync(StfrCoreSimulation c) {
        for (Fuel fuel : Fuel.values())
            if (fuel != Fuel.NONE) {
                c.coreAmounts[fuel.ordinal()] = c.compositeState.amount(id(fuel), false);
                c.caseAmounts[fuel.ordinal()] = c.compositeState.amount(id(fuel), true);
            }
        c.coreHelium4 = c.compositeState.amount("helium4", false);
        c.caseHelium4 = c.compositeState.amount("helium4", true);
        c.coreFuel = Math.max(0,
                c.compositeState.total(false) - c.coreHelium4 - c.compositeState.amount("neutron", false));
        c.caseFuel = Math.max(0,
                c.compositeState.total(true) - c.caseHelium4 - c.compositeState.amount("neutron", true));
    }

    public static double density(StfrCoreSimulation c, boolean inCase) {
        return density(c.compositeState, CompositeRegistry.current(), inCase);
    }

    public static double density(CompositeInventory inventory, CompositeCatalog catalog, boolean inCase) {
        double value = 0;
        for (Substance s : catalog.substances.values())
            value += inventory.amount(s.id, inCase) * s.pressureWeight * StfrCoreSimulation.TERF_UNITS_PER_MB;
        return value;
    }

    static double suppressionFactor(int suppression, int stabilizers) {
        return Math.max(0, (400 - suppression * stabilizers) / 4) / 100D;
    }

    static void react(StfrCoreSimulation c, int stabilizers, int suppression, double coverage) {
        CompositeCatalog catalog = CompositeRegistry.current();
        double suppress = suppressionFactor(suppression, stabilizers);
        double field = Math.max(0, Math.min(1, c.shield / 100)) * Math.max(0, Math.min(1, coverage));
        c.compositeState.discardTraceCoreAmounts();
        double initialCapacity = Math.max(1, CompositeReactionEngine.heatCapacity(c.compositeState, catalog));
        double efficiency = catalog.settings.electricalEfficiency;
        double extraction = efficiency * c.electrodeCaptureCoverage;
        CompositeReactionEngine.Result result = CompositeReactionEngine.tick(c.compositeState, catalog,
                c.coreTemperature, c.reactionFactor, suppress, field, extraction);
        c.reactionRate = result.reacted;
        c.reactionPower = result.releasedEnergy;
        c.compositeElectricalPower = (result.coreHeat + result.caseHeat) * efficiency;
        double ordinaryCaseHeat = result.caseHeat - result.annihilationCaseHeat;
        double annihilationCaseHeat = (result.annihilationCaseHeat + result.displacedReactionHeat) * (1 - extraction)
                + result.displacedPlasmaHeat;
        c.caseTemperature += ordinaryCaseHeat * (1 - extraction) * CASE_HEAT_PER_ENERGY
                + annihilationCaseHeat * ANNIHILATION_CASE_HEAT_PER_ENERGY;
        c.radiation = c.reactionRate * 10 / 12 + result.escapedEnergy * catalog.settings.neutronRadiationFactor;
        double capacity = CompositeReactionEngine.heatCapacity(c.compositeState, catalog);
        double cooling = 0;
        for (Substance s : catalog.substances.values())
            cooling += c.compositeState.amount(s.id, false) * s.radiativeLossWeight;
        cooling *= catalog.settings.radiativeCoolingFactor;
        if (result.annihilated) {
            c.coreTemperature = capacity > 0
                    ? Math.max(0, (result.remainingCoreEnergy - cooling) * 10_000D / capacity)
                    : 0;
            if (capacity == 0)
                c.coreExists = false;
        } else {
            capacity = Math.max(1, capacity);
            cooling = Math.min(result.coreHeat + Math.max(0, c.coreTemperature) * capacity / 10_000D, cooling);
            double coreHeat = result.coreHeat * (1 - extraction) - cooling;
            c.coreTemperature = Math.max(0, (c.coreTemperature * initialCapacity + coreHeat * 10_000D) / capacity);
        }
        sync(c);
    }

    static void transfer(StfrCoreSimulation c, StfrThermalResources resources) {
        for (Substance s : CompositeRegistry.current().substances.values()) {
            if (s.id.equals("helium4") || s.kind.equals("neutral"))
                continue;
            double core = c.compositeState.amount(s.id, false), casing = c.compositeState.amount(s.id, true);
            double released = Math.min(casing, StfrCoreSimulation.flow(casing, c.effectiveVent, 20000) * s.ventFactor);
            if (s.exportable && released > 0)
                resources.ventProduct(s.fluid, released / s.muPerMb);
            double permeated = Math.min(core,
                    StfrCoreSimulation.flow(core, c.effectivePermeability, 5000) * s.permeabilityFactor);
            double enthalpy = s.heatCapacityPerMu * .0001;
            c.caseTemperature = Math.max(-273.15, c.caseTemperature + (permeated * enthalpy * c.coreTemperature
                    - released * enthalpy * Math.max(0, c.caseTemperature * 1000)) / 100_000_000D);
            c.compositeState.set(s.id, false, core - permeated);
            c.compositeState.set(s.id, true, casing - released + permeated);
        }
        sync(c);
    }

    static void storeHelium(StfrCoreSimulation c) {
        c.compositeState.set("helium4", false, c.coreHelium4);
        c.compositeState.set("helium4", true, c.caseHelium4);
    }
}
