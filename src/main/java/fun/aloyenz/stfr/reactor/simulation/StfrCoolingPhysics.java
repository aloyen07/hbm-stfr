package fun.aloyenz.stfr.reactor.simulation;

import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig.Profile;

/** Common pump, freeze/thaw, leak and heat transfer model. */
public class StfrCoolingPhysics {

    public static final int CAPACITY = 300_000;
    Profile profile;
    interface Tanks {

        void reset(Profile profile);

        int cold();

        int hot();

        void fill(int cold, int hot);
    }

    final Tanks tanks;

    StfrCoolingPhysics(Tanks tanks) {
        this.tanks = tanks;
    }

    int target = 100;
    double circulation, open = 1, leakRemainder;
    long heatingTick = Long.MIN_VALUE, drainTick = Long.MIN_VALUE;
    boolean heating, drain, powered = true;
    double input, output;
    final int[] history = new int[120];
    int cursor;
    public int coldAmount() {
        return profile == null ? 0 : tanks.cold();
    }

    public int hotAmount() {
        return profile == null ? 0 : tanks.hot();
    }

    public boolean accepts() {
        return profile != null && !drain;
    }

    public int target() {
        return target;
    }

    public int flow() {
        return (int) Math.round(circulation * open * 100);
    }

    public int passability() {
        return open == 1 ? 100 : (int) (open * 100);
    }

    public boolean heating() {
        return heating;
    }

    public boolean draining() {
        return drain;
    }

    public double input() {
        return input;
    }

    public double output() {
        return output;
    }

    public double balance() {
        return input - output;
    }

    public void adjust(int delta) {
        target = Math.max(0, Math.min(100, target + delta));
    }

    void bind(Profile selected) {
        profile = selected;
        tanks.reset(selected);
        circulation = leakRemainder = 0;
        powered = true;
    }

    long advance(double temperature, boolean running, boolean heat, long budget) {
        StfrCoolingConfig cfg = StfrCoolingConfig.current();
        long used = 0;
        boolean wet = coldAmount() + hotAmount() > 0;
        boolean freezing = temperature < profile.freezingTemperature;
        boolean blocked = open == 0;
        heating = false;
        long preheat = open < 1 ? cfg.heaterHePerTick : freezing && wet ? cfg.holdHePerTick : 0;
        if (heat && preheat > 0 && budget >= preheat) {
            used = preheat;
            heating = true;
        }
        if (heating || !freezing && !blocked)
            open = Math.min(1, open + 1D / profile.thawTicks);
        else if (wet && freezing)
            open = Math.max(0, open - 1D / profile.freezeTicks);
        if (open < 1E-10)
            open = 0;
        if (open > 1 - 1E-10)
            open = 1;

        boolean canPump = running && coldAmount() > 0 && open > 0 && hotAmount() < CAPACITY;
        double desired = canPump ? target / 100D : 0;
        double ramp = 1D / profile.circulationTicks;
        circulation += Math.max(-ramp, Math.min(ramp, desired - circulation));
        if (Math.abs(desired - circulation) < 1E-10)
            circulation = desired;
        if (!canPump)
            circulation = 0;
        long cost = (long) Math.ceil(profile.pumpHePerTick * circulation * circulation);
        powered = cost <= budget - used;
        if (powered)
            used += cost;
        else
            circulation = 0;

        if (heat && drain && open > 0 && (!freezing || heating) && coldAmount() > 0 && hotAmount() < CAPACITY) {
            long perMb = (long) cfg.drainHePerHeat * profile.heatPerMb;
            long available = Math.min(cfg.heaterHePerTick - (heating ? preheat : 0), budget - used);
            int amount = convert((int) (available * open / perMb));
            used += amount * perMb;
            heating |= amount > 0;
        }
        return used;
    }

    int convert(int amount) {
        int moved = Math.min(amount, Math.min(coldAmount(), CAPACITY - hotAmount()));
        if (moved > 0)
            tanks.fill(coldAmount() - moved, hotAmount() + moved);
        return moved;
    }

    double removeHeat(double temperature, double stabilizers) {
        if (profile == null || circulation <= 0 || open <= 0)
            return 0;
        double delta = Math.max(0, temperature - profile.inlet);
        double demand = Math.min(1, delta / (profile.fullPowerTemperature - profile.inlet));
        double heat = Math.min(delta * 100_000D,
                profile.maxHeatRemovalPerTick * stabilizers * circulation * open * demand);
        return (double) convert((int) (heat / profile.heatPerMb)) * profile.heatPerMb;
    }

    public void leak(int rate) {
        if (profile == null || open == 0)
            return;
        double loss = rate * open + leakRemainder;
        leakRemainder = loss % 1;
        int fromCold = Math.min(coldAmount(), (int) loss);
        tanks.fill(coldAmount() - fromCold, Math.max(0, hotAmount() - ((int) loss - fromCold)));
    }

    public void measure(double deltaTemperature, double cooling) {
        // In STFR, removing 100000 heat units cools the case by one degree.
        // Net case losses through venting count as heat out, never as negative input.
        double net = deltaTemperature * 10000D;
        output = Math.max(cooling, -net);
        input = net + output;
        if (Math.abs(input) < 1E-6)
            input = 0;
    }

    public String warning() {
        if (profile == null)
            return "empty";
        if (open == 0)
            return "frozen";
        if (hotAmount() >= CAPACITY)
            return "full";
        if (coldAmount() == 0)
            return "empty";
        if (!powered)
            return "power";
        if (open < 1)
            return "clog";
        if (target == 0)
            return "off";
        return "";
    }

}
