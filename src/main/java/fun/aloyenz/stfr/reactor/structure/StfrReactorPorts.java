package fun.aloyenz.stfr.reactor.structure;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

public final class StfrReactorPorts {

    private StfrReactorPorts() {
    }

    public static boolean portOperational(StfrReactor r, BlockPos pos) {
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (cell.defaultRole != StfrBlockRole.PORT)
                continue;
            EnumFacing direction = StfrRadialSymmetry.sourceDirection(cell.localPos);
            if (direction == null)
                continue;
            BlockPos base = origin.add(cell.localPos);
            if (base.equals(pos) || base.offset(direction).equals(pos))
                return r.hasSection(direction)
                        && (r.componentStatus(direction) == null || r.componentStatus(direction).criticalFailures == 0);
        }
        return false;
    }

    public static boolean portOperational(StfrReactor r, World world, BlockPos pos) {
        if (!r.portOperational(pos))
            return false;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        BlockPos localPort = pos.subtract(origin);
        EnumFacing direction = StfrRadialSymmetry.sourceDirection(localPort);
        if (direction == null)
            return false;
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (StfrRadialSymmetry.sourceDirection(cell.localPos) != direction)
                continue;
            StfrBlockRole role = analyzer == null ? cell.defaultRole : analyzer.getRole(cell.localPos);
            if (role != StfrBlockRole.CRITICAL && role != StfrBlockRole.SUPERCRITICAL)
                continue;
            BlockPos target = origin.add(cell.localPos);
            if (!world.isBlockLoaded(target))
                return false;
            IBlockState actual = world.getBlockState(target);
            actual = StfrStructureValidator.physicalState(world, target, cell, actual, analyzer);
            if (!StfrStructureValidator.matchesCell(cell, role, actual, world, target, analyzer))
                return false;
        }
        return true;
    }

    public static List<TileEntityMultiFluidPort> portsForDirection(StfrReactor r, World world, EnumFacing direction) {
        List<TileEntityMultiFluidPort> result = new ArrayList<>(2);
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (cell.defaultRole != StfrBlockRole.PORT
                    || StfrRadialSymmetry.sourceDirection(cell.localPos) != direction)
                continue;
            BlockPos base = origin.add(cell.localPos);
            for (int i = 0; i < 2; i++) {
                TileEntity tile = world.getTileEntity(i == 0 ? base : base.offset(direction));
                if (tile instanceof TileEntityMultiFluidPort && !result.contains(tile))
                    result.add((TileEntityMultiFluidPort) tile);
            }
        }
        return result;
    }
}
