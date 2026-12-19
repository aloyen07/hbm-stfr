package fun.aloyenz.stfr.reactor.simulation;

import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

class SimulationTanks implements StfrThermalResources, StfrCoolingPhysics.Tanks {

    static final class Volume implements ProductInventory.Volume {

        int amount;
        public int getFill() {
            return amount;
        }

        public void setFill(int amount) {
            this.amount = amount;
        }

        public int color() {
            return 0;
        }
    }

    final ProductInventory products = new ProductInventory(new Volume(), id -> new Volume());
    final StfrCoolingPhysics loop = new StfrCoolingPhysics(this);
    final SteamRecipe recipe;
    int water, steam, cold, hot;
    long energy;

    SimulationTanks(SteamRecipe recipe) {
        this.recipe = recipe;
    }

    public SteamRecipe steamRecipe() {
        return recipe;
    }

    public void reset(StfrCoolingConfig.Profile p) {
        fill(0, 0);
    }

    public void fill(int cold, int hot) {
        this.cold = cold;
        this.hot = hot;
    }

    public int cold() {
        return cold;
    }

    public int hot() {
        return hot;
    }

    public int waterAmount() {
        return water;
    }

    public int steamRoom() {
        return 84000000 - steam;
    }

    public int productRoom() {
        return products.room();
    }

    public void consumeWater(int amount) {
        water -= Math.min(amount, water);
    }

    public int produceSteam(int amount) {
        int moved = Math.min(amount, steamRoom());
        steam += moved;
        return moved;
    }

    public int produceHelium(int amount) {
        return products.insertHelium(amount);
    }

    public void ventProduct(String name, double mb) {
        products.vent(name, mb);
    }

    public double coolSecondary(double temperature, double fraction) {
        return loop.removeHeat(temperature, fraction);
    }

    void exchange(int waterIn, int steamOut, int coldIn, int hotOut, int productOut, long energyOut) {
        water += Math.min(3600000 - water, waterIn);
        steam -= Math.min(steam, steamOut);
        energy -= Math.min(energy, energyOut);
        if (loop.accepts())
            cold += Math.min(StfrCoolingPhysics.CAPACITY - cold, coldIn);
        hot -= Math.min(hot, hotOut);
        for (var c : products.components.values())
            c.volume.setFill(Math.max(0, c.volume.getFill() - productOut));
    }
}
