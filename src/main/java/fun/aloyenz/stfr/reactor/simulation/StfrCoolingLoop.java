package fun.aloyenz.stfr.reactor.simulation;

import com.hbm.inventory.fluid.FluidType;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig.Profile;
import fun.aloyenz.stfr.tile.logic.TileEntityLogicDevice;

/** One secondary loop for the whole reactor. Only finished hot fluid can leave through a port. */
public final class StfrCoolingLoop extends StfrCoolingPhysics {

    StfrCoolingLoop(Tanks tanks) {
        super(tanks);
    }
    // Keep inventories intact if an administrator temporarily removes a recipe.
    private NBTTagCompound unavailable;

    public String name() {
        return profile == null ? unavailable == null ? "--" : "CONFIG ERROR" : profile.fluid;
    }

    public String select(FluidType fluid, boolean offline) {
        return select(fluid, offline, StfrCoolingConfig.current());
    }

    String select(FluidType fluid, boolean offline, StfrCoolingConfig config) {
        if (!offline)
            return "offline";
        if (unavailable != null)
            return "missing";
        if (coldAmount() + hotAmount() > 0)
            return "occupied";
        if (open < 1)
            return "blocked";
        Profile selected = fluid == null ? null : config.find(fluid.getName());
        if (selected == null || selected.binding.cold != fluid)
            return "unsupported";
        bind(selected);
        return "selected";
    }

    // Renewed by every powered transmitter face. Removing a lever, cable or loaded
    // transmitter cannot leave a permanent switch on, even with multiple controllers.
    public void holdHeating(long tick) {
        heatingTick = tick;
    }

    public void holdDrain(long tick) {
        drainTick = tick;
        drain = true;
    }

    public void tick(StfrReactor r, World world) {
        long now = world.getTotalWorldTime();
        drain = drainTick >= now - 1;
        boolean heat = heatingTick >= now - 1;
        boolean offline = r.runState() == StfrReactor.RunState.OFFLINE;
        input = output = 0;
        heating = false;
        if (profile == null)
            return;
        boolean active = !r.catastrophic();
        boolean demand = active && (heat || !offline && coldAmount() > 0 && (target > 0 || circulation > 0));
        TileEntityLogicDevice frame = demand ? StfrLogicNetwork.coolingMainframe(world, r) : null;
        long budget = frame == null ? 0 : frame.creativeMainframe() ? Long.MAX_VALUE : frame.getPower();
        double temperature = r.core().caseTemperature();
        if (offline)
            temperature = Math.max(StfrCoolingConfig.current().ambientTemperature, temperature);
        long used = advance(temperature, active && !offline, heat && active, budget);
        if (frame != null && used > 0 && !frame.creativeMainframe())
            frame.usePower(used);
    }

    @Override
    public String warning() {
        return unavailable != null ? "config" : super.warning();
    }

    public void sample() {
        history[cursor++] = (int) Math.round(input);
        history[cursor++] = (int) Math.round(output);
        cursor %= history.length;
    }

    public void snapshot(NBTTagCompound tag) {
        int[] sorted = new int[history.length];
        for (int i = 0; i < sorted.length; i++)
            sorted[i] = history[(cursor + i) % history.length];
        tag.setIntArray("heatHistory", sorted);
        tag.setDouble("heatIn", input);
        tag.setDouble("heatOut", output);
        tag.setString("coolingWarning", warning());
    }

    NBTTagCompound write() {
        if (unavailable != null)
            return unavailable.copy();
        NBTTagCompound n = new NBTTagCompound();
        n.setInteger("target", target);
        if (profile == null)
            return n;
        n.setString("fluid", profile.fluid);
        n.setString("output", profile.binding.hot.getName());
        n.setInteger("cold", coldAmount());
        n.setInteger("hot", hotAmount());
        n.setDouble("open", open);
        n.setDouble("flow", circulation);
        n.setDouble("leak", leakRemainder);
        return n;
    }

    void read(NBTTagCompound n) {
        read(n, StfrCoolingConfig.current());
    }

    void read(NBTTagCompound n, StfrCoolingConfig config) {
        profile = null;
        unavailable = null;
        tanks.reset(null);
        open = 1;
        circulation = leakRemainder = 0;
        target = n.hasKey("target") ? Math.max(0, Math.min(100, n.getInteger("target"))) : 100;
        if (!n.hasKey("fluid"))
            return;
        Profile selected = config.find(n.getString("fluid"));
        if (selected == null || selected.binding.hot == null
                || !selected.binding.hot.getName().equals(n.getString("output"))) {
            if (n.getInteger("cold") > 0 || n.getInteger("hot") > 0)
                unavailable = n.copy();
            return;
        }
        bind(selected);
        tanks.fill(Math.max(0, Math.min(CAPACITY, n.getInteger("cold"))),
                Math.max(0, Math.min(CAPACITY, n.getInteger("hot"))));
        open = Math.max(0, Math.min(1, n.getDouble("open")));
        circulation = Math.max(0, Math.min(1, n.getDouble("flow")));
        leakRemainder = n.getDouble("leak");
    }
}
