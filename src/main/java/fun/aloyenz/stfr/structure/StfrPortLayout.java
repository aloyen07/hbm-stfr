package fun.aloyenz.stfr.structure;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Immutable local geometry. Both mounting depths belong to the same section. */
public final class StfrPortLayout {

    private static final Map<BlockPos, EnumFacing> DIRECTIONS = new HashMap<>();
    private static final Map<EnumFacing, List<StfrStructureTemplate.Cell>> SECTIONS = new EnumMap<>(EnumFacing.class);
    private static final List<BlockPos> POSITIONS;
    private static final List<BlockPos> MOUNTS;
    private static final Map<EnumFacing, List<StfrStructureTemplate.Cell>> CRITICAL = new EnumMap<>(EnumFacing.class);

    static {
        List<BlockPos> positions = new ArrayList<>(), mounts = new ArrayList<>();
        for (EnumFacing side : EnumFacing.VALUES)
            SECTIONS.put(side, new ArrayList<>());
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            EnumFacing side = StfrRadialSymmetry.sourceDirection(cell.localPos);
            if (side == null)
                continue;
            SECTIONS.get(side).add(cell);
            if (cell.defaultRole == StfrBlockRole.PORT) {
                mounts.add(cell.localPos);
                positions.add(cell.localPos);
                positions.add(cell.localPos.offset(side));
            }
        }
        POSITIONS = List.copyOf(positions);
        MOUNTS = List.copyOf(mounts);
        SECTIONS.forEach((side, cells) -> {
            List<StfrStructureTemplate.Cell> critical = new ArrayList<>();
            for (StfrStructureTemplate.Cell cell : cells)
                if (cell.defaultRole == StfrBlockRole.CRITICAL || cell.defaultRole == StfrBlockRole.SUPERCRITICAL)
                    critical.add(cell);
            CRITICAL.put(side, List.copyOf(critical));
        });
        for (BlockPos pos : positions)
            DIRECTIONS.put(pos, StfrRadialSymmetry.sourceDirection(pos));
        SECTIONS.replaceAll((side, cells) -> List.copyOf(cells));
    }

    private StfrPortLayout() {
    }

    public static List<BlockPos> mounts() {
        return MOUNTS;
    }

    public static List<StfrStructureTemplate.Cell> critical(EnumFacing side) {
        return CRITICAL.get(side);
    }

    public static List<BlockPos> positions() {
        return POSITIONS;
    }

    public static EnumFacing direction(BlockPos local) {
        return DIRECTIONS.get(local);
    }

    public static List<StfrStructureTemplate.Cell> section(EnumFacing side) {
        return SECTIONS.get(side);
    }
}
