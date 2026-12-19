package fun.aloyenz.stfr.tile.fluid;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import net.minecraft.nbt.NBTTagCompound;

import fun.aloyenz.stfr.reactor.fuel.StfrFluids;

/** Separate buffers retain their contents when the identifier selects another fluid. */
final class StfrCapsuleFillerTanks {

    static final int CAPACITY = 16_000;
    private final TileEntityCapsuleFiller owner;
    private final Map<String, FluidTankNTM> tanks = new LinkedHashMap<>();

    StfrCapsuleFillerTanks(TileEntityCapsuleFiller owner) {
        this.owner = owner;
    }

    FluidTankNTM get(FluidType type) {
        return tanks.computeIfAbsent(type.getName(), key -> new FluidTankNTM(type, CAPACITY).withOwner(owner))
                .withPressure(owner.isMagnetic() ? 0 : type == Fluids.WATER ? 1 : 5);
    }

    FluidTankNTM[] all() {
        return tanks.values().toArray(new FluidTankNTM[0]);
    }

    void write(NBTTagCompound tag) {
        NBTTagCompound buffers = new NBTTagCompound();
        for (Map.Entry<String, FluidTankNTM> entry : tanks.entrySet())
            entry.getValue().writeToNBT(buffers, entry.getKey());
        tag.setTag("buffers", buffers);
    }

    void read(NBTTagCompound tag) {
        tanks.clear();
        NBTTagCompound buffers = tag.getCompoundTag("buffers");
        for (String key : buffers.getKeySet()) {
            if (!buffers.hasKey(key, 3))
                continue;
            FluidType type = Fluids.fromName(StfrFluids.migrateFuel(key));
            if (type != Fluids.NONE)
                load(buffers, key, type);
        }
        if (!tag.hasKey("buffers", 10)) {
            load(tag, "deuterium", Fluids.DEUTERIUM);
            load(tag, "water", Fluids.WATER);
            load(tag, "nitrogen", StfrFluids.LIQUID_NITROGEN);
        }
    }

    private void load(NBTTagCompound tag, String key, FluidType type) {
        if (type == null || !tag.hasKey(key))
            return;
        FluidTankNTM tank = get(type);
        tank.readFromNBT(tag, key);
        int amount = tank.getFill();
        tank.setTankType(type);
        tank.changeTankSize(CAPACITY);
        tank.setFill(Math.max(0, Math.min(CAPACITY, amount)));
        get(type);
    }
}
