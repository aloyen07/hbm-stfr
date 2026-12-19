package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.*;

/** Original reaction arithmetic, kept unchanged while composite channels are prepared. */
final class StfrLegacyReactions {

    private StfrLegacyReactions() {
    }

    static void tick(StfrCoreSimulation c, int stabilizers, int suppression) {
        double reactivity = StfrCoreSimulation.reactivity(c.coreTemperature) * c.reactionFactor;
        c.effectiveReactivity = reactivity;
        int reactionMultiplier = Math.max(0, (400 - suppression * stabilizers) / 4);
        for (Fuel substance : LEGACY_FUELS) {
            int index = substance.ordinal();
            double reacted = Math.min(c.coreAmounts[index], Math.floor(reactivity * 1_000_000D * .0000000017D
                    * c.coreAmounts[index] * TERF_UNITS_PER_MB * reactionMultiplier) / TERF_UNITS_PER_MB);
            c.coreAmounts[index] -= reacted;
            c.coreHelium4 += reacted * Math.max(0D, Math.min(1D, StfrCoreSimulation.heliumYield(substance)));
            c.reactionRate += reacted;
            double kevTotal = substance == Fuel.HELIUM3 ? 10950D : substance == Fuel.TRITIUM ? 9125D : 3650D;
            c.reactionPower += Math.floor(kevTotal * .862D) * reacted * TERF_UNITS_PER_MB / 10000D;
        }
    }
}
