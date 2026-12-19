package fun.aloyenz.stfr.reactor.simulation;

import java.util.Objects;
import java.util.function.IntSupplier;

import net.minecraft.nbt.NBTTagCompound;

import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

/** One physical mB reserved from a capsule, metered into the core each tick. */
public final class StfrFuelFeed {

    private String substance;
    private double stored;

    StfrFuelFeed copy() {
        var feed = new StfrFuelFeed();
        feed.substance = substance;
        feed.stored = stored;
        return feed;
    }

    public void clear() {
        substance = null;
        stored = 0;
    }

    boolean containsOther(String incoming) {
        return stored > 0 && !Objects.equals(substance, incoming);
    }

    public double storedMb() {
        return stored;
    }

    public Fuel fuel() {
        return substance == null ? Fuel.NONE : StfrCompositeCore.fuel(substance);
    }

    public static double demand(int setting) {
        return setting * 24D / 10_000D;
    }

    public void tick(StfrCoreSimulation core, double demand, Fuel incoming, IntSupplier drainOne) {
        tick(core, demand, incoming == Fuel.NONE ? null : StfrCompositeCore.id(incoming), drainOne);
    }

    public void tick(StfrCoreSimulation core, double demand, String incoming, IntSupplier drainOne) {
        if (!Double.isFinite(demand) || demand <= 0)
            return;
        double delivered = release(core, demand);
        double remaining = demand - delivered;
        if (remaining > 1E-12 && incoming != null && drainOne.getAsInt() == 1) {
            substance = incoming;
            stored = 1D;
            release(core, remaining);
        }
    }

    private double release(StfrCoreSimulation core, double demand) {
        double amount = Math.min(demand, stored);
        if (amount <= 0)
            return 0;
        core.injectPhysicalFraction(substance, amount);
        stored -= amount;
        if (stored == 0)
            substance = null;
        return amount;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("fuel", fuel().name());
        if (substance != null)
            tag.setString("substance", substance);
        tag.setDouble("storedMb", stored);
        return tag;
    }

    public void read(NBTTagCompound tag) {
        substance = tag.hasKey("substance") ? tag.getString("substance") : null;
        if (substance == null) {
            try {
                Fuel fuel = Fuel.valueOf(tag.getString("fuel"));
                substance = fuel == Fuel.NONE ? null : StfrCompositeCore.id(fuel);
            } catch (IllegalArgumentException ignored) {
            }
        }
        double amount = tag.getDouble("storedMb");
        stored = substance != null && Double.isFinite(amount) ? Math.max(0, Math.min(1, amount)) : 0;
        if (stored == 0)
            substance = null;
    }
}
