package fun.aloyenz.stfr.reactor.simulation;

import java.util.function.Function;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** One shared capacity. HBM pipes require one typed view for each component. */
public final class StfrProducts extends ProductInventory {

    private int lastRevision;
    private FluidTankNTM[] outlets;
    // Preserve data from optional fluid providers while they are absent.
    private NBTTagCompound unavailable = new NBTTagCompound();

    private record Outlet(FluidTankNTM tank) implements Volume {

        public int getFill() {
            return tank.getFill();
        }

        public void setFill(int amount) {
            tank.setFill(amount);
        }

        public int color() {
            return tank.getTankType().getColor();
        }
    }

    StfrProducts(FluidTankNTM heliumTank) {
        this(new Outlet(heliumTank), name -> {
            FluidType type = Fluids.fromName(name);
            if (type == Fluids.NONE)
                return null;
            return new Outlet(new FluidTankNTM(type, CAPACITY));
        });
    }

    StfrProducts(Volume heliumTank, Function<String, Volume> create) {
        super(heliumTank, create);
    }

    public FluidTankNTM[] outlets() {
        if (outlets == null || revision != lastRevision) {
            lastRevision = revision;
            outlets = components.values().stream().map(c -> c.volume).filter(Outlet.class::isInstance)
                    .map(v -> ((Outlet) v).tank()).toArray(FluidTankNTM[]::new);
        }
        return outlets;
    }

    void write(NBTTagCompound tag) {
        NBTTagCompound saved = unavailable.copy();
        for (var entry : components.entrySet()) {
            Component c = entry.getValue();
            if (c.volume.getFill() == 0 && c.pending == 0)
                continue;
            NBTTagCompound part = new NBTTagCompound();
            // Existing saves and the legacy reactor use the outer helium4 tag.
            if (c != helium)
                part.setInteger("amount", c.volume.getFill());
            part.setDouble("pending", c.pending);
            saved.setTag(entry.getKey(), part);
        }
        tag.setTag("ventProducts", saved);
    }

    void read(NBTTagCompound tag) {
        reset();
        helium.pending = 0;
        helium.accepted = helium.input = helium.output = 0;
        unavailable = new NBTTagCompound();
        NBTTagCompound saved = tag.getCompoundTag("ventProducts");
        for (String name : saved.getKeySet()) {
            // Previously exported fluids remain drainable when exportable is turned off.
            NBTTagCompound part = saved.getCompoundTag(name);
            if (!components.containsKey(name)) {
                Volume volume = create.apply(name);
                if (volume == null) {
                    unavailable.setTag(name, part.copy());
                    continue;
                }
                components.put(name, new Component(volume, name));
            }
            Component c = components.get(name);
            c.pending = Math.max(0, part.getDouble("pending"));
            if (c != helium) {
                int amount = Math.max(0, part.getInteger("amount"));
                int stored = Math.min(amount, room());
                c.volume.setFill(stored);
                c.pending += amount - stored;
            }
        }
        for (Component c : components.values())
            c.previous = c.volume.getFill();
    }

    public void snapshot(NBTTagCompound tag) {
        tag.setInteger("stored", amount());
        NBTTagList list = new NBTTagList();
        for (Component c : components.values()) {
            NBTTagCompound row = new NBTTagCompound();
            row.setString("symbol", c.symbol);
            row.setInteger("color", c.volume.color());
            row.setInteger("amount", c.volume.getFill());
            row.setInteger("in", c.input);
            row.setInteger("out", c.output);
            list.appendTag(row);
        }
        tag.setTag("products", list);
    }
}
