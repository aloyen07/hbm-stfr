package fun.aloyenz.stfr.reactor.structure;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrMiscRole;
import fun.aloyenz.stfr.structure.StfrPortLayout;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

public final class StfrReactorPorts {

    private StfrReactorPorts() {
    }

    public static boolean portOperational(StfrReactor r, BlockPos pos) {
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        EnumFacing direction = StfrPortLayout.direction(pos.subtract(origin));
        return direction != null && r.hasSection(direction)
                && (r.componentStatus(direction) == null || r.componentStatus(direction).criticalFailures == 0);
    }

    public static boolean portOperational(StfrReactor r, World world, BlockPos pos) {
        if (!r.portOperational(pos))
            return false;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        EnumFacing direction = StfrPortLayout.direction(pos.subtract(origin));
        return sectionIntact(world, r, direction, StfrStructureValidator.matchingAnalyzer(world, r.center));
    }

    public static boolean sectionIntact(World world, StfrReactor r, EnumFacing direction,
            TileEntityStructureAnalyzer analyzer) {
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        // Analyzer overrides may promote any cell, so only the default layout can use the filtered list.
        List<StfrStructureTemplate.Cell> cells = analyzer == null
                ? StfrPortLayout.critical(direction)
                : StfrPortLayout.section(direction);
        for (StfrStructureTemplate.Cell cell : cells) {
            StfrBlockRole role = analyzer == null ? cell.defaultRole : analyzer.getRole(cell.localPos);
            if (role != StfrBlockRole.CRITICAL && role != StfrBlockRole.SUPERCRITICAL)
                continue;
            BlockPos target = origin.add(cell.localPos);
            if (!world.isBlockLoaded(target))
                return false;
            IBlockState actual = world.getBlockState(target);
            if (actual.getBlock().hasTileEntity(actual))
                actual = StfrStructureValidator.physicalState(world, target, cell, actual, analyzer);
            if (actual == cell.expected
                    && StfrStructureValidator.miscRole(cell, analyzer) != StfrMiscRole.INJECTOR_PLACEABLE)
                continue;
            if (!StfrStructureValidator.matchesCell(cell, role, actual, world, target, analyzer))
                return false;
        }
        return true;
    }

    public static List<TileEntityMultiFluidPort> portsForDirection(StfrReactor r, World world, EnumFacing direction) {
        List<TileEntityMultiFluidPort> result = new ArrayList<>(2);
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        for (BlockPos local : StfrPortLayout.positions()) {
            if (StfrPortLayout.direction(local) != direction)
                continue;
            if (world.getTileEntity(origin.add(local)) instanceof TileEntityMultiFluidPort port
                    && !result.contains(port))
                result.add(port);
        }
        return result;
    }
}
