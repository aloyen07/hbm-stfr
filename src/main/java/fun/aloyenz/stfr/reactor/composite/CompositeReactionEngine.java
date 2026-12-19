package fun.aloyenz.stfr.reactor.composite;

import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** Conservative priority integration. Products enter inventories at substep boundaries. */
public final class CompositeReactionEngine {

    private CompositeReactionEngine() {
    }

    /** Gross energy in U for one set of the configured reactant quantities. */
    public static double energyPerExtent(Reaction reaction) {
        return "legacy_terf_dd".equals(reaction.model)
                ? Math.floor(3650D * .862D) * 10D / 10000D
                : reaction.energy.perReaction;
    }

    public static final class Result {

        public double coreHeat, caseHeat, escapedEnergy, reacted, neutronGenerated, releasedEnergy;
        // Separate thermal routing from gross reaction output and electrical yield.
        public double annihilationCaseHeat, displacedReactionHeat, displacedPlasmaHeat;
        public boolean annihilated;
        public double remainingCoreEnergy;
    }
    private static final class Request {

        final Reaction reaction;
        double remaining;
        Request(Reaction reaction, double amount) {
            this.reaction = reaction;
            remaining = amount;
        }
    }
    public static Result tick(CompositeInventory inventory, CompositeCatalog catalog, double temperature,
            double reactivityFactor, double suppressionFactor, double confinement) {
        return tick(inventory, catalog, temperature, reactivityFactor, suppressionFactor, confinement, 0);
    }

    public static Result tick(CompositeInventory inventory, CompositeCatalog catalog, double temperature,
            double reactivityFactor, double suppressionFactor, double confinement, double extraction) {
        inventory.resetRates();
        inventory.discardTraceCoreAmounts();
        Result result = new Result();
        double initialCoreEnergy = temperature * heatCapacity(inventory, catalog) / 10_000D;
        double seconds = 1D / (20 * catalog.settings.substeps);
        for (int step = 0; step < catalog.settings.substeps; step++) {
            double heatBefore = result.coreHeat, neutronBefore = result.neutronGenerated;
            Map<String, Double> products = new LinkedHashMap<>();
            for (int first = 0; first < catalog.reactions.size();) {
                int end = first + 1;
                while (end < catalog.reactions.size()
                        && catalog.reactions.get(end).priority == catalog.reactions.get(first).priority)
                    end++;
                List<Request> requests = new ArrayList<>();
                for (int i = first; i < end; i++) {
                    Reaction r = catalog.reactions.get(i);
                    if (!r.enabled)
                        continue;
                    double amount = extent(inventory, catalog, r, temperature, reactivityFactor, suppressionFactor,
                            confinement, seconds, false);
                    if (amount > 0)
                        requests.add(new Request(r, amount));
                }
                first = end;
                if (requests.isEmpty())
                    continue;
                double groupHeatBefore = result.coreHeat;
                boolean hasAnnihilation = requests.stream().anyMatch(request -> isAnnihilation(request.reaction));
                double capacityBefore = hasAnnihilation ? heatCapacity(inventory, catalog, products) : 0;
                double annihilationCoreHeat = allocate(inventory, requests, products, result, catalog);
                double otherCoreHeat = result.coreHeat - groupHeatBefore - annihilationCoreHeat;
                if (hasAnnihilation) {
                    double capacityAfter = heatCapacity(inventory, catalog, products);
                    double retained = capacityBefore > 0 ? Math.min(1, capacityAfter / capacityBefore) : 0;
                    if (!result.annihilated)
                        result.remainingCoreEnergy = initialCoreEnergy + groupHeatBefore * (1 - extraction);
                    // The surviving plasma keeps its share of stored heat and of the new pulse.
                    double carried = result.remainingCoreEnergy * (1 - retained);
                    double diverted = annihilationCoreHeat * (1 - retained);
                    result.displacedPlasmaHeat += carried;
                    result.displacedReactionHeat += diverted;
                    result.remainingCoreEnergy = result.remainingCoreEnergy * retained
                            + (otherCoreHeat + annihilationCoreHeat * retained) * (1 - extraction);
                    result.annihilated = true;
                } else if (result.annihilated) {
                    result.remainingCoreEnergy += otherCoreHeat * (1 - extraction);
                }
                if (result.annihilated) {
                    double capacity = discardTraces(inventory, catalog, result, products);
                    temperature = capacity > 0 ? Math.max(0, result.remainingCoreEnergy * 10_000D / capacity) : 0;
                } else
                    inventory.discardTraceCoreAmounts();
            }
            for (Map.Entry<String, Double> entry : products.entrySet())
                inventory.add(entry.getKey(), false, entry.getValue());
            inventory.neutronEnergy += result.neutronGenerated - neutronBefore;
            // Temperature feedback is estimated inside the tick; the caller commits heat once.
            double capacity = discardTraces(inventory, catalog, result, Collections.emptyMap());
            if (result.annihilated)
                temperature = capacity > 0 ? Math.max(0, result.remainingCoreEnergy * 10_000D / capacity) : 0;
            else
                temperature = Math.max(0,
                        temperature + (result.coreHeat - heatBefore) * 10_000 / Math.max(1, capacity));
        }
        neutrons(inventory, catalog, result);
        discardTraces(inventory, catalog, result, Collections.emptyMap());
        return result;
    }

    private static double discardTraces(CompositeInventory inventory, CompositeCatalog catalog, Result result,
            Map<String, Double> pendingProducts) {
        double before = result.annihilated ? heatCapacity(inventory, catalog, pendingProducts) : 0;
        inventory.discardTraceCoreAmounts();
        double after = heatCapacity(inventory, catalog, pendingProducts);
        if (before > 0 && after < before)
            result.remainingCoreEnergy *= after / before;
        return after;
    }

    public static CompositeInventory preview(CompositeInventory source, CompositeCatalog catalog, double temperature,
            double factor, double suppression, double field) {
        CompositeInventory inv = source.copy();
        inv.discardTraceCoreAmounts();
        Result result = new Result();
        Map<String, Double> products = new LinkedHashMap<>();
        for (int first = 0; first < catalog.reactions.size();) {
            int end = first + 1;
            while (end < catalog.reactions.size()
                    && catalog.reactions.get(end).priority == catalog.reactions.get(first).priority)
                end++;
            List<Request> requests = new ArrayList<>();
            for (int i = first; i < end; i++) {
                Reaction r = catalog.reactions.get(i);
                if (!r.enabled)
                    continue;
                double amount = extent(inv, catalog, r, temperature, factor, suppression, field, .05, true);
                if (amount > 0)
                    requests.add(new Request(r, amount));
            }
            allocate(inv, requests, products, result, catalog);
            inv.discardTraceCoreAmounts();
            first = end;
        }
        return inv;
    }

    private static double extent(CompositeInventory inv, CompositeCatalog c, Reaction r, double temperature,
            double factor, double suppression, double field, double seconds, boolean preview) {
        double limit = Double.POSITIVE_INFINITY;
        for (Map.Entry<String, Double> e : r.reactants.entrySet())
            limit = Math.min(limit, inv.amount(e.getKey(), false) / e.getValue());
        if (limit <= 0)
            return 0;
        if (r.model.equals("legacy_terf_dd")) {
            double rate = StfrCoreSimulation.reactivity(temperature) * factor;
            double continuous = rate * 1_000_000D * .0000000017D * inv.amount("deuterium", false)
                    * Math.round(suppression * 100);
            // Only the display is continuous; TERF kinetics retain their original quantization.
            double reacted = preview
                    ? continuous
                    : Math.floor(rate * 1_000_000D * .0000000017D * inv.amount("deuterium", false) * 10D
                            * Math.round(suppression * 100)) / 10D;
            return Math.min(limit, reacted * seconds * 20);
        }
        double theta = temperature / StfrCoreSimulation.CORE_TEMP_NOMINAL;
        double curve = curve(r.temperature, theta);
        if (curve <= 0 || r.kinetics.rateConstant == 0)
            return 0;
        double logarithm = Math.log(r.kinetics.rateConstant) + Math.log(c.settings.referenceAmount) + Math.log(seconds)
                + Math.log(curve);
        for (Map.Entry<String, Double> e : r.kinetics.orders.entrySet()) {
            double amount = inv.amount(e.getKey(), false);
            if (amount <= 0)
                return 0;
            logarithm += e.getValue() * Math.log(amount / c.settings.referenceAmount);
        }
        double controlled = (r.controls.suppression ? suppression : 1) * (r.controls.confinement ? field : 1) * factor;
        return Math.min(limit, Math.exp(Math.min(700, logarithm)) * Math.max(0, controlled));
    }

    private static double curve(Temperature t, double theta) {
        if (theta < t.minimumTheta)
            return 0;
        if (t.curve.equals("none"))
            return 1;
        if (t.curve.equals("legacy"))
            return StfrCoreSimulation.reactivity(theta * StfrCoreSimulation.CORE_TEMP_NOMINAL);
        if (theta <= 0)
            return 0;
        double x = Math.log(theta / t.peakTheta) / t.width;
        return Math.exp(-.5 * x * x);
    }

    private static boolean isAnnihilation(Reaction reaction) {
        return "annihilation".equals(reaction.policy);
    }

    private static double allocate(CompositeInventory inv, List<Request> requests, Map<String, Double> products,
            Result result, CompositeCatalog c) {
        double annihilationCoreHeat = 0;
        // Progressive allocation frees surplus budgets when another reactant limits a channel.
        for (int round = 0; round <= requests.size(); round++) {
            Map<String, Double> demand = new TreeMap<>();
            for (Request request : requests)
                if (request.remaining > 0) {
                    boolean available = true;
                    for (String id : request.reaction.reactants.keySet())
                        if (inv.amount(id, false) <= 0)
                            available = false;
                    if (!available) {
                        request.remaining = 0;
                        continue;
                    }
                    for (Map.Entry<String, Double> e : request.reaction.reactants.entrySet())
                        demand.merge(e.getKey(), e.getValue() * request.remaining, Double::sum);
                }
            Map<Request, Double> granted = new LinkedHashMap<>();
            for (Request request : requests)
                if (request.remaining > 0) {
                    double scale = 1;
                    for (String id : request.reaction.reactants.keySet())
                        scale = Math.min(scale, inv.amount(id, false) / demand.get(id));
                    double amount = request.remaining * Math.max(0, Math.min(1, scale));
                    if (amount > 0)
                        granted.put(request, amount);
                }
            if (granted.isEmpty())
                break;
            Map<String, Double> consumed = new TreeMap<>();
            for (Map.Entry<Request, Double> grant : granted.entrySet()) {
                Request request = grant.getKey();
                Reaction r = request.reaction;
                double extent = grant.getValue();
                request.remaining = Math.max(0, request.remaining - extent);
                for (Map.Entry<String, Double> e : r.reactants.entrySet())
                    consumed.merge(e.getKey(), e.getValue() * extent, Double::sum);
                for (Map.Entry<String, Double> e : r.products.entrySet())
                    products.merge(e.getKey(), e.getValue() * extent, Double::sum);
                double energy = energyPerExtent(r) * extent;
                result.releasedEnergy += energy;
                result.coreHeat += energy * r.energy.distribution.core;
                result.caseHeat += energy * r.energy.distribution.caseHeat;
                if (isAnnihilation(r)) {
                    annihilationCoreHeat += energy * r.energy.distribution.core;
                    result.annihilationCaseHeat += energy * r.energy.distribution.caseHeat;
                }
                result.escapedEnergy += energy * r.energy.distribution.escape;
                result.neutronGenerated += energy * r.energy.distribution.neutrons;
                result.reacted += extent;
                inv.reactionExtents.merge(r.id, extent, Double::sum);
                inv.reactionEnergy.merge(r.id, energy, Double::sum);
                inv.reactionPower.merge(r.id, energy * c.settings.hePerEnergyUnit, Double::sum);
            }
            for (Map.Entry<String, Double> e : consumed.entrySet()) {
                double before = inv.amount(e.getKey(), false), amount = Math.min(before, e.getValue());
                if (e.getKey().equals("neutron") && before > 0) {
                    double heat = inv.neutronEnergy * Math.min(1, amount / before);
                    inv.neutronEnergy -= heat;
                    result.caseHeat += heat;
                }
                inv.set(e.getKey(), false, Math.max(0, before - amount));
                inv.consumption.merge(e.getKey(), amount, Double::sum);
            }
        }
        return annihilationCoreHeat;
    }

    private static void neutrons(CompositeInventory inv, CompositeCatalog c, Result result) {
        double rate = c.settings.neutronAbsorptionPerSecond + c.settings.neutronEscapePerSecond;
        double count = inv.amount("neutron", false);
        if (rate <= 0 || count <= 0)
            return;
        double fraction = 1 - Math.exp(-rate / 20);
        double energy = inv.neutronEnergy * fraction;
        inv.set("neutron", false, count * (1 - fraction));
        inv.neutronEnergy -= energy;
        result.caseHeat += energy * c.settings.neutronAbsorptionPerSecond / rate;
        result.escapedEnergy += energy * c.settings.neutronEscapePerSecond / rate;
    }

    public static double heatCapacity(CompositeInventory inv, CompositeCatalog c) {
        double result = 0;
        for (Substance s : c.substances.values())
            result += inv.amount(s.id, false) * s.heatCapacityPerMu * .0001;
        return result;
    }

    private static double heatCapacity(CompositeInventory inv, CompositeCatalog c,
            Map<String, Double> pendingProducts) {
        double capacity = heatCapacity(inv, c);
        for (Map.Entry<String, Double> entry : pendingProducts.entrySet())
            capacity += entry.getValue() * c.substances.get(entry.getKey()).heatCapacityPerMu * .0001D;
        return capacity;
    }
}
