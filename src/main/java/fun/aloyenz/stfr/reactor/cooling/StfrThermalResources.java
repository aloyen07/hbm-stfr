package fun.aloyenz.stfr.reactor.cooling;

/** Storage boundary of the thermal calculation, independent of world/port lifecycle. */
public interface StfrThermalResources {

    default SteamRecipe steamRecipe() {
        return HbmSteamRecipe.resolve();
    }

    default double coolSecondary(double temperature, double stabilizers) {
        return 0;
    }

    int waterAmount();

    int steamRoom();

    int productRoom();

    void consumeWater(int amount);

    int produceSteam(int amount);

    int produceHelium(int amount);

    /** Vented quantities are in mB and may be fractional. */
    default void ventProduct(String fluid, double millibuckets) {
    }

}
