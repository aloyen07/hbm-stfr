package fun.aloyenz.stfr.tile.structure;

import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class AnalyzerRadialRoles {

    private AnalyzerRadialRoles() {
    }

    static int apply(TileEntityStructureAnalyzer analyzer, BlockPos local, @Nullable BlockPos anchor,
            StfrBlockRole role) {
        if (!analyzer.containsLocalPos(local))
            return 0;
        EnumFacing source = StfrRadialSymmetry.sourceDirection(local);
        if (source == null) {
            analyzer.setRole(local, role);
            return 1;
        }
        StfrStructureTemplate.Cell sourceCell = StfrStructureTemplate.cellAt(local);
        boolean markBreach = !analyzer.isCaseBreach(local);
        StfrStructureTemplate.Cell anchorCell = anchor == null ? null : StfrStructureTemplate.cellAt(anchor);
        boolean airRole = role.requiresAir()
                || role == StfrBlockRole.UNASSIGNED && analyzer.getRole(local).requiresAir();
        boolean mustAir = role == StfrBlockRole.MUST_AIR
                || role == StfrBlockRole.UNASSIGNED && analyzer.getRole(local) == StfrBlockRole.MUST_AIR;
        Map<EnumFacing, BlockPos> targets = StfrRadialSymmetry.copies(local, source);
        Map<EnumFacing, BlockPos> anchors = anchorCell == null ? null : StfrRadialSymmetry.copies(anchor, source);
        int changed = 0;
        for (Map.Entry<EnumFacing, BlockPos> entry : targets.entrySet()) {
            BlockPos target = entry.getValue();
            if (!analyzer.containsLocalPos(target))
                continue;
            StfrStructureTemplate.Cell targetCell = StfrStructureTemplate.cellAt(target);
            if (airRole) {
                if (sourceCell != null || targetCell != null)
                    continue;
            } else if (sourceCell == null || targetCell == null || !StfrRadialSymmetry
                    .sameBlockType(sourceCell.expected.getBlock(), targetCell.expected.getBlock())) {
                continue;
            }
            if (anchors != null) {
                BlockPos targetAnchor = anchors.get(entry.getKey());
                StfrStructureTemplate.Cell targetAnchorCell = StfrStructureTemplate.cellAt(targetAnchor);
                if (targetAnchorCell == null || !StfrRadialSymmetry.sameBlockType(targetAnchorCell.expected.getBlock(),
                        anchorCell.expected.getBlock()))
                    continue;
            } else if (mustAir && entry.getKey() != source) {
                // Without a matching boundary block there is no safe way to identify
                // a fuel-slot clearance in another turbine.
                continue;
            }
            if (role == StfrBlockRole.CASE_BREACH) {
                if (targetCell == null || analyzer.isCaseBreach(target) == markBreach)
                    continue;
                analyzer.editCaseBreach(target, markBreach);
                changed++;
                continue;
            }
            if (role == StfrBlockRole.UNASSIGNED)
                analyzer.editCaseBreach(target, false);
            if (analyzer.getRole(target) == role)
                continue;
            if (role == StfrBlockRole.UNASSIGNED && targetCell == null
                    && !StfrStructureTemplate.airRoles().containsKey(target))
                analyzer.roles.remove(target.toLong());
            else
                analyzer.roles.put(target.toLong(), role);
            changed++;
        }
        if (changed > 0)
            analyzer.sync();
        return changed;
    }
}
