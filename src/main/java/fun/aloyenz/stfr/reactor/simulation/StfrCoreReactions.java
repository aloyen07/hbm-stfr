package fun.aloyenz.stfr.reactor.simulation;

/** Dispatch point for the future pair-reaction catalog. */
final class StfrCoreReactions {

    private StfrCoreReactions() {
    }

    static void tick(StfrCoreSimulation core, int stabilizers, int suppression) {
        // Composite-only fuels are stored but have no reaction or physical effects yet.
        StfrLegacyReactions.tick(core, stabilizers, suppression);
    }
}
