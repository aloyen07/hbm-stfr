package fun.aloyenz.stfr.reactor.cooling;

/** Integral conversion, supplied by HBM or a captured machine profile. */
public record SteamRecipe(int water, int steam) {

    public SteamRecipe {
        if (water <= 0 || steam <= 0)
            throw new IllegalArgumentException("Invalid water/steam ratio");
    }
}
