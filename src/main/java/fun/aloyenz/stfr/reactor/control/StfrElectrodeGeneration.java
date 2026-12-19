package fun.aloyenz.stfr.reactor.control;

/** Electrical collection is independent of the turbine cooling water/steam circuit. */
public final class StfrElectrodeGeneration {

    private StfrElectrodeGeneration() {
    }

    public static long power(double reactionMw, double coverage, double hePerMw, long maximum) {
        if (!Double.isFinite(reactionMw) || !Double.isFinite(coverage) || reactionMw <= 0 || coverage <= 0
                || !Double.isFinite(hePerMw) || hePerMw <= 0 || maximum <= 0)
            return 0;
        return (long) Math.floor(Math.min(maximum, reactionMw * Math.min(1D, coverage) * hePerMw));
    }
}
