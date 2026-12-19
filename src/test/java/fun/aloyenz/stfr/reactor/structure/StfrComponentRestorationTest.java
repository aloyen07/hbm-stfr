package fun.aloyenz.stfr.reactor.structure;

import static fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest.check;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.structure.StfrBlockRole;

class StfrComponentRestorationTest {

    @Test
    void restorationLevels() {
        StfrComponentStatus.Builder partial = new StfrComponentStatus.Builder(EnumFacing.UP);
        partial.optionalTotal = 3;
        partial.defect(new BlockPos(14, 24, 14), StfrBlockRole.OPTIONAL_EFFICIENCY, "WRONG_BLOCK", "expected", "air");
        partial.defect(new BlockPos(15, 24, 14), StfrBlockRole.SEAL, "WRONG_BLOCK", "expected", "air");
        check(new StfrComponentStatus(partial).turbineStructureValid,
                "Partial efficiency loss can leave a turbine running");
        check(new StfrComponentStatus(partial).restorationLevel() == 0,
                "A running turbine with a missing optional block is not fully restored");
        StfrComponentStatus.Builder functional = new StfrComponentStatus.Builder(EnumFacing.UP);
        functional.defect(new BlockPos(15, 24, 14), StfrBlockRole.SEAL, "WRONG_BLOCK", "expected", "air");
        check(new StfrComponentStatus(functional).restorationLevel() == 1,
                "Seal damage permits the functional recovery level");
        StfrComponentStatus.Builder complete = new StfrComponentStatus.Builder(EnumFacing.UP);
        check(new StfrComponentStatus(complete).restorationLevel() == 2,
                "Restoring seals completes the second recovery level");
        complete.secondaryElectrodeMask = 7;
        check(new StfrComponentStatus(complete).restorationLevel() == 0,
                "All electrode chains must work before a recovery notice");
    }
}
