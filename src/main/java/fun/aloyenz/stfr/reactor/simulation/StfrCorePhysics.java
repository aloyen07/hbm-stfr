package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.composite.CompositeInventory.MIN_CORE_AMOUNT;
import static fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.StfrShieldControl;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;
import fun.aloyenz.stfr.reactor.experiment.ShieldLoad;

/** One physical core/case integration step. */
public final class StfrCorePhysics {

    private StfrCorePhysics() {
    }

    // The deterministic part of the post-integration operating effects.
    public static void passiveCaseCooling(StfrCoreSimulation core) {
        if (core.caseTemperature() >= 1500)
            core.coolCase(.3);
    }

    static double spinChange(double rotation, double casePressure, int offset, int stabilizers) {
        double absoluteRpm = Math.abs(rotation) / 1000D;
        double slowRate = (absoluteRpm + (absoluteRpm >= 3000D ? 1D + casePressure : 0D)) / 4D + 50D;
        double spinChange = offset * 120D * stabilizers;
        if (rotation >= 3500)
            spinChange -= Math.min(slowRate, rotation);
        else if (rotation <= -3500)
            spinChange += Math.min(slowRate, -rotation);
        else if (rotation >= 20)
            spinChange -= 10;
        else if (rotation <= -20)
            spinChange += 10;
        else if (rotation >= 1)
            spinChange -= 1;
        else if (rotation <= 0)
            spinChange += 1;
        return spinChange;
    }

    static void tick(StfrCoreSimulation c, StfrThermalResources resources, int workingStabilizers, int injection,
            int suppression, int offset, int permeability, int lasers, int vent, boolean produceSteam,
            double electrodeCoverage, boolean leakingCase) {
        c.reactionPower = c.reactionRate = c.heatTransferRate = c.coolingRate = c.radiation = 0;
        if (!c.compositePhysics)
            discardLegacyTraces(c);
        if (!c.coreExists) {
            if (c.compositePhysics) {
                StfrCompositeCore.react(c, Math.min(4, Math.max(0, workingStabilizers)), suppression,
                        electrodeCoverage);
                c.pressure = c.coreDensity() + c.pressureBonus;
            }
            return;
        }
        int stabilizers = Math.min(4, Math.max(0, workingStabilizers));
        double caseDensity = c.caseDensity();
        double coreShc;
        if (c.compositePhysics) {
            StfrCompositeCore.react(c, stabilizers, suppression, electrodeCoverage);
            coreShc = Math.max(1, CompositeReactionEngine.heatCapacity(c.compositeState, CompositeRegistry.current()));
        } else {
            coreShc = Math.max(1D, (c.coreFuel * TERF_UNITS_PER_MB * SHC_PER_MOLE
                    + c.coreHelium4 * StfrCoreSimulation.heliumDensityFactor() * TERF_UNITS_PER_MB * 20.785512186D)
                    * .00001D);

            StfrCoreReactions.tick(c, stabilizers, suppression);
            c.radiation = c.reactionRate * TERF_UNITS_PER_MB / 12D;
            c.coreTemperature += c.reactionPower * 10_000D / coreShc;
        }
        if (!c.compositePhysics)
            discardLegacyTraces(c);
        else
            c.totals();

        c.pressure = c.coreDensity() + c.pressureBonus;
        c.casePressure = caseDensity * .000001D * (c.caseTemperature * 100_000D + 100_000_000D) / 10_000D;
        double absoluteRpm = Math.abs(c.rotation) / 1000D;
        ShieldLoad load = ShieldLoad.at(absoluteRpm, c.pressure);
        c.mssr = load.mssr();
        c.pressureStress = load.pressure();
        c.rigidityStress = load.rigidity();
        c.spinStress = load.spin();
        c.shieldStress = load.total();

        c.rotation += spinChange(c.rotation, c.casePressure, offset, stabilizers);

        double laserHeat = c.coreExists ? Math.min(c.capacitor, lasers * 50D * stabilizers / 4D) : 0;
        c.capacitor -= laserHeat;
        c.coreTemperature += laserHeat * 1000D / coreShc;

        if (!c.flowInitialized) {
            c.effectivePermeability = permeability;
            c.effectiveVent = vent;
            c.flowInitialized = true;
        } else {
            // One second time constant; a knob change does not step the flow.
            c.effectivePermeability += (permeability - c.effectivePermeability) * .05D;
            c.effectiveVent += (vent - c.effectiveVent) * .05D;
        }
        // Original order: leak existing case contents, vent, then permeate the core.
        if (leakingCase)
            c.leakCase();
        if (c.compositePhysics)
            StfrCompositeCore.transfer(c, resources);
        else
            for (Fuel substance : LEGACY_FUELS) {
                int i = substance.ordinal();
                double released = StfrCoreSimulation.flow(c.caseAmounts[i], c.effectiveVent, 20000D);
                c.caseAmounts[i] -= released;
                double permeated = StfrCoreSimulation.flow(c.coreAmounts[i], c.effectivePermeability, 5000D);
                c.coreAmounts[i] -= permeated;
                c.caseAmounts[i] += permeated;
            }
        c.totals();
        Substance helium = c.compositePhysics ? CompositeRegistry.current().substances.get("helium4") : null;
        double releasedHelium = Math.min(c.caseHelium4, StfrCoreSimulation.flow(c.caseHelium4, c.effectiveVent, 20000D)
                * (helium == null ? 1 : helium.ventFactor));
        c.caseHelium4 -= releasedHelium;
        double permeatedHelium = Math.min(c.coreHelium4,
                StfrCoreSimulation.flow(c.coreHelium4, c.effectivePermeability, 5000D)
                        * (helium == null ? 1 : helium.permeabilityFactor));
        if (helium != null)
            c.caseTemperature = Math.max(-273.15, c.caseTemperature + helium.heatCapacityPerMu * .0001
                    * (permeatedHelium * c.coreTemperature - releasedHelium * Math.max(0, c.caseTemperature * 1000))
                    / 100_000_000D);
        c.coreHelium4 -= permeatedHelium;
        c.caseHelium4 += permeatedHelium;
        if (c.compositePhysics) {
            StfrCompositeCore.storeHelium(c);
            c.compositeState.discardTraceCoreAmounts();
            c.totals();
        } else
            discardLegacyTraces(c);
        if (c.compositePhysics)
            coreShc = Math.max(1, CompositeReactionEngine.heatCapacity(c.compositeState, CompositeRegistry.current()));
        if (!c.compositePhysics || helium != null && helium.exportable)
            c.productRemainder += releasedHelium / (helium == null ? PLASMA_UNITS_PER_MB : helium.muPerMb);
        int output = Math.min((int) c.productRemainder, resources.productRoom());
        int delivered = resources.produceHelium(output);
        c.productRemainder -= Math.min(output, Math.max(0, delivered));

        cool(c, resources, workingStabilizers, produceSteam);
        double heatRaw = transfer(absoluteRpm, c.casePressure, c.coreTemperature, c.caseTemperature, coreShc,
                c.compositePhysics);
        c.heatTransferRate = heatRaw / 10_000D;
        if (c.coreTemperature / 1000D > c.caseTemperature) {
            c.caseTemperature += heatRaw / 1000D / 100_000D;
            c.coreTemperature -= heatRaw / coreShc;
        }
        c.coreTemperature = Math.max(0D, c.coreTemperature);
        c.caseTemperature = Math.max(-273.15D, c.caseTemperature);

        double shieldBefore = c.shield;
        c.shield = StfrShieldControl.advance(c.shield, c.shieldStress, workingStabilizers, electrodeCoverage);
        // Resonance search deliberately overloads the field to compress the
        // core. The displayed stress remains real, but the driven field cannot
        // consume its own integrity while the destabilizer has power.
        if (c.shieldOverdrive)
            c.shield = Math.max(shieldBefore, c.shield);

        c.pressure = c.coreDensity() + c.pressureBonus;
        caseDensity = c.caseDensity();
        c.casePressure = Math.max(0D, caseDensity * .000001D * (c.caseTemperature * 100_000D + 100_000_000D) / 10_000D);
    }

    static void cool(StfrCoreSimulation c, StfrThermalResources resources, int workingStabilizers,
            boolean produceSteam) {
        StfrCoolingConfig config = StfrCoolingConfig.current();
        StfrCoolingConfig.Primary primary = config.primary;
        double capacityFraction = Math.max(0, Math.min(6, workingStabilizers)) / 6D;
        double rawCooling = Math.max(0,
                Math.floor((c.caseTemperature - primary.boilingTemperature) * 100_000D / primary.transferDivisor));
        double capCharge = Math.min(1000D, Math.min(MAX_CAPACITOR - c.capacitor, rawCooling));
        c.capacitor += capCharge;
        SteamRecipe steamStep = resources.steamRecipe();
        c.steamBlocked = false;
        c.steamProduced = 0;
        if (produceSteam && steamStep != null) {
            double heatPerWater = primary.heatPerMb;
            int waterPerOperation = steamStep.water();
            int steamPerOperation = steamStep.steam();
            double boilExact = (rawCooling - capCharge) / heatPerWater + c.steamRemainder;
            double operationsWanted = Math.min(Math.floor(boilExact / waterPerOperation),
                    Math.floor(primary.maxHeatRemovalPerTick * capacityFraction / heatPerWater / waterPerOperation));
            int operationsByWater = resources.waterAmount() / waterPerOperation;
            int operationsBySteam = resources.steamRoom() / steamPerOperation;
            int boilingOperations = (int) Math.min(operationsWanted, Math.min(operationsByWater, operationsBySteam));
            c.steamBlocked = operationsBySteam < operationsWanted;
            // Unperformed whole operations leave their heat in the case.
            c.steamRemainder = boilExact % waterPerOperation;
            if (boilingOperations > 0) {
                c.steamProduced = resources.produceSteam(boilingOperations * steamPerOperation);
                int waterUsed = c.steamProduced / steamPerOperation * waterPerOperation;
                resources.consumeWater(waterUsed);
                double heatRemoved = waterUsed * heatPerWater;
                c.coolingRate = heatRemoved / 10D;
                c.caseTemperature -= heatRemoved / 100_000D;
            }
        } else {
            c.steamRemainder = 0;
        }

        if (produceSteam) {
            double removed = resources.coolSecondary(c.caseTemperature, capacityFraction);
            c.coolingRate += removed / 10D;
            c.caseTemperature -= removed / 100_000D;
        }
    }

    static double transfer(double absoluteRpm, double casePressure, double coreTemperature, double caseTemperature,
            double coreShc, boolean compositePhysics) {
        double heatRaw = (absoluteRpm + 69_000D) * 1.4285714285714286E-16D;
        heatRaw *= casePressure * 10_000D + 4_200_000D;
        // Preserve legacy transfer through the D-D operating point. Hotter composite
        // mixtures conduct more heat without changing the amount of energy available.
        double transfer = Math.min(coreTemperature, 2_000_000D);
        if (compositePhysics && coreTemperature > CORE_TEMP_NOMINAL)
            transfer *= Math.pow(coreTemperature / CORE_TEMP_NOMINAL,
                    StfrCoolingConfig.current().compositeTransferExponent);
        heatRaw *= transfer;
        heatRaw = Math.max(0D, heatRaw * 2857.142857142857D);
        // TERF's integer arithmetic can wrap when SHC collapses. Preserve the
        // formula, but never transfer more thermal energy than the core has
        // above the case temperature.
        double availableHeat = Math.max(0D, coreTemperature - caseTemperature * 1000D) * coreShc;
        heatRaw = Math.min(heatRaw, availableHeat);
        return heatRaw;
    }

    private static void discardLegacyTraces(StfrCoreSimulation c) {
        for (int i = 1; i < c.coreAmounts.length; i++)
            if (c.coreAmounts[i] < MIN_CORE_AMOUNT)
                c.coreAmounts[i] = 0;
        if (c.coreHelium4 < MIN_CORE_AMOUNT)
            c.coreHelium4 = 0;
        c.totals();
    }
}
