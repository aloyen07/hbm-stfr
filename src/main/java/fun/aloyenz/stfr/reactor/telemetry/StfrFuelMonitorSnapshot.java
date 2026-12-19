package fun.aloyenz.stfr.reactor.telemetry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import fun.aloyenz.stfr.item.fuel.ItemFuelCapsule;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.reactor.structure.StfrReactorChecks;
import fun.aloyenz.stfr.reactor.structure.StfrStructureValidator;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

/** Physical slot discovery is shared by supported-input statistics and monitors. */
public final class StfrFuelMonitorSnapshot {

    private StfrFuelMonitorSnapshot() {
    }

    public static NBTTagCompound capture(StfrReactor reactor, World world) {
        NBTTagCompound result = new NBTTagCompound();
        TileEntityFuelSlot[] slots = new TileEntityFuelSlot[6];
        BlockPos origin = reactor.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, reactor.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (!StfrReactorChecks.fuelSlotCell(reactor, world, cell, analyzer))
                continue;
            EnumFacing face = StfrRadialSymmetry.sourceDirection(cell.localPos);
            TileEntity tile = world.getTileEntity(origin.add(cell.localPos));
            if (face == null || !(tile instanceof TileEntityFuelSlot))
                continue;
            TileEntityFuelSlot candidate = (TileEntityFuelSlot) tile;
            TileEntityFuelSlot previous = slots[face.getIndex()];
            if (previous == null || score(candidate) > score(previous))
                slots[face.getIndex()] = candidate;
        }
        int supported = 0;
        for (EnumFacing face : EnumFacing.VALUES) {
            NBTTagCompound row = new NBTTagCompound();
            TileEntityFuelSlot slot = slots[face.getIndex()];
            if (slot != null)
                supported |= 1 << face.getIndex();
            row.setInteger("input", reactor.fuelInputLevel(face));
            row.setBoolean("selected", face == reactor.selectedFuelDirection());
            row.setString("status", !reactor.hasSection(face) ? "NO SIGNAL" : slot == null ? "NOT SUPPORTED" : "");
            row.setInteger("capacity",
                    slot == null ? ItemFuelCapsule.CAPACITY : ItemFuelCapsule.getCapacity(slot.getCapsule()));
            FluidStack fluid = slot == null ? null : ItemFuelCapsule.getFluid(slot.getCapsule());
            row.setInteger("remaining", fluid == null ? 0 : fluid.amount);
            writeFuelType(row, fluid, slot != null && slot.isLocked() && slot.getPhase() == TileEntityFuelSlot.READY);
            result.setTag(face.getName(), row);
        }
        reactor.updateSupportedFuelInputs(supported);
        return result;
    }

    // The contents remain in the capsule after unlocking, but the input is disconnected.
    static void writeFuelType(NBTTagCompound row, FluidStack fluid, boolean connected) {
        var type = connected && fluid != null ? fluid.getFluid() : null;
        row.setString("fuelSymbol", StfrCapsuleFluids.symbol(type));
        row.setInteger("fuelColor", StfrCapsuleFluids.color(type));
    }

    private static int score(TileEntityFuelSlot slot) {
        return (slot.isLocked() ? 4 : 0) + (!slot.getCapsule().isEmpty() ? 2 : 0)
                + (slot.getPhase() == TileEntityFuelSlot.READY ? 1 : 0);
    }
}
