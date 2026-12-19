package fun.aloyenz.stfr.reactor.structure;

import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import fun.aloyenz.stfr.item.fuel.ItemFuelCapsule;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

public final class StfrReactorChecks {

    private StfrReactorChecks() {
    }

    public static int sealFailures(StfrReactor r) {
        int failures = 0;
        for (StfrComponentStatus status : r.componentStatuses().values())
            failures += status.sealFailures;
        return failures;
    }

    public static boolean caseIntact(StfrReactor r, World world) {
        if (r.sealFailures() > 0)
            return false;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (!r.operatingCaseCell(cell))
                continue;
            BlockPos pos = origin.add(cell.localPos);
            if (!StfrStructureValidator.matchesCell(cell, cell.defaultRole, world.getBlockState(pos), world, pos,
                    analyzer))
                return false;
        }
        return true;
    }

    public static boolean operatingCaseCell(StfrReactor r, StfrStructureTemplate.Cell cell) {
        int depth = Math.max(Math.abs(cell.localPos.getX() - 14),
                Math.max(Math.abs(cell.localPos.getY() - 14), Math.abs(cell.localPos.getZ() - 14)));
        return r.caseBreachBlock(cell.localPos) || cell.defaultRole == StfrBlockRole.SEAL
                || depth <= 5 && (cell.defaultRole == StfrBlockRole.RADIATION_SHIELD
                        || cell.defaultRole == StfrBlockRole.HATCH_FIXED);
    }

    public static Map<BlockPos, StfrBlockRole> chamberAirRoles(StfrReactor r, World world) {
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        return analyzer == null ? StfrStructureTemplate.airRoles() : analyzer.airRoles();
    }

    public static boolean sectionHasPort(StfrReactor r, World world, EnumFacing side) {
        for (TileEntityMultiFluidPort port : StfrReactorPorts.portsForDirection(r, world, side))
            if (r.portOperational(port.getPos()))
                return true;
        return false;
    }

    public static boolean hasReadyFuel(StfrReactor r, World world) {
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        int readySections = 0;
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (!fuelSlotCell(r, world, cell, analyzer))
                continue;
            TileEntity tile = world.getTileEntity(origin.add(cell.localPos));
            if (!(tile instanceof TileEntityFuelSlot))
                continue;
            TileEntityFuelSlot slot = (TileEntityFuelSlot) tile;
            if (slot.getPhase() != TileEntityFuelSlot.READY || !slot.isLocked())
                continue;
            FluidStack fluid = ItemFuelCapsule.getFluid(slot.getCapsule());
            if (acceptsStartupFluid(fluid)) {
                readySections++;
            }
        }
        // confirm_startup in TERF requires a non-empty injection list, not two
        // completed directions. Mixtures are tracked independently by the core.
        return readySections >= 1;
    }

    public static boolean fuelSlotCell(StfrReactor r, World world, StfrStructureTemplate.Cell cell,
            TileEntityStructureAnalyzer analyzer) {
        if (cell.defaultRole == StfrBlockRole.FUEL_SLOT)
            return true;
        if (!StfrStructureValidator.optionalFuelSlot(cell, analyzer))
            return false;
        BlockPos pos = r.center.subtract(StfrStructureTemplate.CENTER).add(cell.localPos);
        return world.getTileEntity(pos) instanceof TileEntityFuelSlot && StfrStructureValidator.matchesCell(cell,
                cell.defaultRole, world.getBlockState(pos), world, pos, analyzer);
    }

    static boolean acceptsStartupFluid(FluidStack fluid) {
        return fluid != null && fluid.amount > 0 && CompositeRegistry.substance(fluid.getFluid()) != null;
    }
}
