package fun.aloyenz.stfr.reactor.composite;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

class CompositeReactionEngineTest {

    static CompositeCatalog defaults() {
        return CompositeDefaults.create();
    }

    static CompositeCatalog only(CompositeCatalog original, Reaction... reactions) {
        original.settings.substeps = 1;
        original.settings.neutronAbsorptionPerSecond = 0;
        original.settings.neutronEscapePerSecond = 0;
        return new CompositeCatalog(original.settings, new ArrayList<>(original.substances.values()),
                Arrays.asList(reactions), Collections.emptyMap());
    }

    static Reaction find(CompositeCatalog catalog, String id) {
        return catalog.reactions.stream().filter(r -> r.id.equals(id)).findFirst().get();
    }

    static CompositeReactionEngine.Result tick(CompositeInventory inventory, CompositeCatalog catalog) {
        return CompositeReactionEngine.tick(inventory, catalog, StfrCoreSimulation.CORE_TEMP_NOMINAL * .6, 1, 1, 1);
    }

    @Test
    void defaultCatalogValidatesAndBothAntimattersAnnihilateSymmetrically() {
        for (String anti : new String[]{"antimatter", "antischrabidium"}) {
            CompositeCatalog defaults = defaults();
            Reaction reaction = find(defaults, "ann_deuterium_" + anti);
            CompositeCatalog catalog = only(defaults, reaction);
            CompositeInventory a = new CompositeInventory(), b = new CompositeInventory();
            double antiAmount = 100 / catalog.substances.get(anti).massPerMu;
            a.add("deuterium", false, 50);
            a.add(anti, false, antiAmount);
            b.add(anti, false, antiAmount);
            b.add("deuterium", false, 50);
            CompositeReactionEngine.Result x = tick(a, catalog), y = tick(b, catalog);
            assertEquals(0, a.amount("deuterium", false), 1E-8);
            assertEquals(0, a.amount(anti, false), 1E-8);
            assertEquals(a.amounts(false), b.amounts(false));
            assertEquals(x.releasedEnergy, y.releasedEnergy);
            assertEquals(50 * reaction.energy.perReaction, x.releasedEnergy, 1E-6);
            assertEquals(x.releasedEnergy, x.coreHeat + x.caseHeat + x.escapedEnergy, 1E-6);
        }
    }

    @Test
    void equalPriorityCompetesFairlyAndDoesNotReuseProductsInTheSameSubstep() {
        CompositeCatalog d = defaults();
        Reaction a = new Reaction();
        a.id = "water_to_h";
        a.temperature.curve = "none";
        a.kinetics.rateConstant = 1E12;
        a.reactants.put("water", 1D);
        a.kinetics.orders.put("water", 1D);
        a.products.put("hydrogen", 18D);
        Reaction b = new Reaction();
        b.id = "water_to_he";
        b.temperature.curve = "none";
        b.kinetics.rateConstant = 1E12;
        b.reactants.put("water", 1D);
        b.kinetics.orders.put("water", 1D);
        b.products.put("helium4", 4.5);
        Reaction c = new Reaction();
        c.id = "h_to_water";
        c.priority = 0;
        c.temperature.curve = "none";
        c.kinetics.rateConstant = 1E12;
        c.reactants.put("hydrogen", 18D);
        c.kinetics.orders.put("hydrogen", 1D);
        c.products.put("water", 1D);
        CompositeCatalog catalog = only(d, b, c, a);
        CompositeInventory inv = new CompositeInventory();
        inv.add("water", false, 100);
        tick(inv, catalog);
        assertEquals(0, inv.amount("water", false));
        assertEquals(900, inv.amount("hydrogen", false), 1E-9);
        assertEquals(225, inv.amount("helium4", false), 1E-9);
        assertEquals(0, inv.reactionExtents.getOrDefault("h_to_water", 0D));
    }

    @Test
    void fusionNeutronsCarryTheirOwnEnergyAndCaptureDepositsItOnce() {
        CompositeCatalog d = defaults();
        Reaction fusion = find(d, "dt_fusion");
        fusion.kinetics.rateConstant = 1E15;
        CompositeInventory inv = new CompositeInventory();
        inv.add("deuterium", false, 1);
        inv.add("tritium", false, 1);
        CompositeReactionEngine.Result fusionResult = tick(inv, only(d, fusion));
        assertEquals(1, inv.amount("neutron", false), 1E-9);
        assertEquals(24, inv.neutronEnergy, 1E-9);
        assertEquals(6, fusionResult.coreHeat, 1E-9);
        assertEquals(0, fusionResult.caseHeat);
        Reaction capture = find(d, "li6_capture");
        capture.kinetics.rateConstant = 1E15;
        inv.add("lithium6", false, 1);
        CompositeReactionEngine.Result captured = tick(inv, only(d, capture));
        assertEquals(0, inv.amount("neutron", false), 1E-9);
        assertEquals(0, inv.neutronEnergy, 1E-9);
        assertEquals(24, captured.caseHeat, 1E-9);
        assertEquals(8, captured.coreHeat, 1E-9);
    }

    @Test
    void priorityConsumesTritiumBeforeLegacyDdAndSuppressionCannotStopAnnihilation() {
        CompositeCatalog d = defaults();
        Reaction dt = find(d, "dt_fusion");
        dt.kinetics.rateConstant = 1E15;
        CompositeCatalog c = only(d, find(d, "legacy_dd"), dt);
        CompositeInventory inv = new CompositeInventory();
        inv.add("deuterium", false, 100);
        inv.add("tritium", false, 100);
        tick(inv, c);
        assertEquals(100, inv.reactionExtents.get("dt_fusion"), 1E-8);
        assertEquals(0, inv.reactionExtents.getOrDefault("legacy_dd", 0D));
        CompositeInventory anti = new CompositeInventory();
        anti.add("deuterium", false, 1);
        anti.add("antimatter", false, 2);
        CompositeReactionEngine.tick(anti, only(d, find(d, "ann_deuterium_antimatter")), 0, 1, 0, 0);
        assertEquals(0, anti.total(false), 1E-8);
    }

    @Test
    void commonNeutronPoolPreservesEnergyThroughSavingAndLosses() {
        CompositeCatalog d = defaults();
        CompositeCatalog c = only(d);
        c.settings.neutronAbsorptionPerSecond = 1;
        c.settings.neutronEscapePerSecond = 1;
        CompositeInventory inv = new CompositeInventory();
        inv.add("neutron", false, 100);
        inv.neutronEnergy = 1000;
        CompositeInventory restored = new CompositeInventory();
        restored.read(inv.write());
        CompositeReactionEngine.Result result = tick(restored, c);
        assertEquals(1000, restored.neutronEnergy + result.caseHeat + result.escapedEnergy, 1E-9);
        assertEquals(result.caseHeat, result.escapedEnergy, 1E-9);
        assertTrue(restored.amount("neutron", false) < 100);
    }
}
