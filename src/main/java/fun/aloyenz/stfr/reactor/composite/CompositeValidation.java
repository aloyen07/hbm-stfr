package fun.aloyenz.stfr.reactor.composite;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;

final class CompositeValidation {

    private CompositeValidation() {
    }

    static void require(boolean condition, String field) {
        if (!condition)
            throw new IllegalArgumentException(field);
    }

    static boolean finite(double n) {
        return Double.isFinite(n) && n >= 0 && n <= 1E15;
    }

    static void id(String id, String field) {
        require(id != null && id.matches("[a-z][a-z0-9_]{0,63}"), field + ": invalid id " + id);
    }

    static void validate(CompositeCatalog c) {
        Settings s = c.settings;
        require(s != null && s.schemaVersion == 1, "reactor.json: unsupported schemaVersion");
        require(s.ignitionObservationTicks >= 5 && s.ignitionObservationTicks <= 1200 && finite(s.ignitionMinimumPower)
                && s.ignitionMinimumPower > 0 && finite(s.ignitionRelativeMinimum) && s.ignitionRelativeMinimum <= 1,
                "reactor.json: ignition thresholds");
        require(s.substeps >= 1 && s.substeps <= 128, "reactor.json: substeps must be 1..128");
        require(finite(s.referenceAmount) && s.referenceAmount > 0, "reactor.json: referenceAmount");
        require(finite(s.electricalEfficiency) && s.electricalEfficiency <= 1, "reactor.json: electricalEfficiency");
        require(finite(s.hePerEnergyUnit) && s.maxGenerationPerTick >= 0
                && s.onlineEnergyCapacity >= s.maxGenerationPerTick, "reactor.json: generation");
        require(finite(s.neutronAbsorptionPerSecond) && finite(s.neutronEscapePerSecond)
                && finite(s.neutronRadiationFactor) && finite(s.radiativeCoolingFactor), "reactor.json: losses");
        require(!c.substances.isEmpty(), "substances.json: empty catalog");
        Set<String> fluids = new HashSet<>();
        for (Substance v : c.substances.values()) {
            id(v.id, "substances.json");
            require(Arrays.asList("matter", "antimatter", "neutral").contains(v.kind), v.id + ": kind");
            require(v.symbol != null && !v.symbol.isEmpty() && v.symbol.length() <= 16, v.id + ": symbol");
            require(v.color >= 0 && v.color <= 0xFFFFFF, v.id + ": color");
            require(finite(v.muPerMb) && v.muPerMb >= 1E-12 && finite(v.massPerMu) && v.massPerMu >= 1E-12,
                    v.id + ": quantity/mass");
            require(finite(v.heatCapacityPerMu) && finite(v.pressureWeight) && finite(v.radiativeLossWeight)
                    && finite(v.permeabilityFactor) && finite(v.ventFactor), v.id + ": physical properties");
            require(!v.exportable || v.fluid != null && !v.fluid.isEmpty() && !v.kind.equals("neutral"),
                    v.id + ": exportable substances require a fluid and ventilation");
            if (v.fluid != null && !v.fluid.isEmpty())
                require(fluids.add(v.fluid), "substances.json: duplicate fluid " + v.fluid);
        }
        Set<String> reactions = new HashSet<>();
        for (Reaction r : c.reactions) {
            id(r.id, "reactions.json");
            require(reactions.add(r.id), "reactions.json: duplicate id " + r.id);
            require(r.model != null && Arrays.asList("mass_action", "legacy_terf_dd").contains(r.model),
                    r.id + ": model");
            quantities(c, r.reactants, r.id + ".reactants", true);
            quantities(c, r.products, r.id + ".products", false);
            require(r.kinetics != null && finite(r.kinetics.rateConstant), r.id + ": kinetics.rateConstant");
            quantities(c, r.kinetics.orders, r.id + ".kinetics.orders", false);
            for (String key : r.kinetics.orders.keySet())
                require(r.reactants.containsKey(key), r.id + ": order for non-reactant " + key);
            require(r.temperature != null && Arrays.asList("none", "lognormal", "legacy").contains(r.temperature.curve),
                    r.id + ": temperature.curve");
            require(finite(r.temperature.minimumTheta) && finite(r.temperature.peakTheta) && r.temperature.peakTheta > 0
                    && finite(r.temperature.width) && r.temperature.width > 0, r.id + ": temperature");
            require(r.energy != null && finite(r.energy.perReaction) && r.energy.distribution != null
                    && r.controls != null, r.id + ": energy/controls");
            Distribution d = r.energy.distribution;
            require(finite(d.core) && finite(d.caseHeat) && finite(d.neutrons) && finite(d.escape)
                    && Math.abs(d.core + d.caseHeat + d.neutrons + d.escape - 1) < 1E-9,
                    r.id + ": energy fractions must sum to 1");
            require(d.neutrons == 0 || r.products.getOrDefault("neutron", 0D) > 0,
                    r.id + ": neutron energy without neutron products");
            if (r.model.equals("legacy_terf_dd")) {
                require(r.kinetics.rateConstant == 0 && r.temperature.curve.equals("legacy") && r.controls.suppression
                        && !r.controls.confinement, r.id + ": legacy D-D uses fixed kinetics/controls");
                require(r.reactants.size() == 1 && r.reactants.getOrDefault("deuterium", 0D) == 1
                        && r.products.size() == 1 && r.products.getOrDefault("helium4", 0D) > 0,
                        r.id + ": legacy D-D shape");
            } else if ("annihilation".equals(r.policy)) {
                double matter = 0, antimatter = 0;
                for (Map.Entry<String, Double> entry : r.reactants.entrySet()) {
                    Substance v = c.substances.get(entry.getKey());
                    if (v.kind.equals("matter"))
                        matter += v.massPerMu * entry.getValue();
                    else if (v.kind.equals("antimatter"))
                        antimatter += v.massPerMu * entry.getValue();
                }
                require(matter > 0 && Math.abs(matter - antimatter) <= matter * 1E-9,
                        r.id + ": annihilation requires equal opposite masses");
                require(r.products.isEmpty(), r.id + ": annihilation products must be empty");
            } else {
                require(Arrays.asList("conserved", "fictional").contains(r.policy), r.id + ": policy");
                double mass = mass(c, r.reactants);
                require(Math.abs(mass - mass(c, r.products)) <= mass * 1E-9, r.id + ": mass is not conserved");
            }
        }
        for (Map.Entry<String, Output> entry : c.outputs.entrySet()) {
            require(entry.getKey().matches("[A-Z][A-Z0-9_]{0,47}"), "outputs.json: invalid name " + entry.getKey());
            Output o = entry.getValue();
            require(o != null && CompositeOutputs.SOURCES.contains(o.source),
                    "outputs.json: unknown source for " + entry.getKey());
            require(Arrays.asList("core", "case").contains(o.region), entry.getKey() + ": region");
            require(Arrays.asList("compact", "fixed", "scientific", "percent").contains(o.format) && o.precision >= 0
                    && o.precision <= 8, entry.getKey() + ": format/precision");
            require(o.unit != null && o.unit.length() <= 32 && !o.unit.matches(".*[\\p{Cntrl}].*"),
                    entry.getKey() + ": unit");
            if (o.source.startsWith("substance."))
                require(c.substances.containsKey(o.substance), entry.getKey() + ": unknown substance");
            if (o.source.startsWith("reaction."))
                require(reactions.contains(o.reaction), entry.getKey() + ": unknown reaction");
        }
    }

    private static void quantities(CompositeCatalog c, Map<String, Double> values, String field, boolean required) {
        require(values != null && (!required || !values.isEmpty()), field + ": empty map");
        for (Map.Entry<String, Double> e : values.entrySet())
            require(c.substances.containsKey(e.getKey()) && e.getValue() != null && finite(e.getValue())
                    && e.getValue() >= 1E-12, field + ": unknown substance or invalid coefficient " + e.getKey());
    }

    private static double mass(CompositeCatalog c, Map<String, Double> values) {
        double mass = 0;
        for (Map.Entry<String, Double> entry : values.entrySet())
            mass += c.substances.get(entry.getKey()).massPerMu * entry.getValue();
        return mass;
    }
}
