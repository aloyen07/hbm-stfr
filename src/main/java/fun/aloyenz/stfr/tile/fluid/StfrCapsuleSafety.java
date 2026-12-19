package fun.aloyenz.stfr.tile.fluid;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class StfrCapsuleSafety {

    private StfrCapsuleSafety() {
    }

    static void explode(World world, BlockPos filler, TileEntityFuelSlot slot) {
        if (world.isRemote)
            return;
        if (slot != null) {
            slot.removeForBreak();
            world.setBlockToAir(slot.getPos());
        }
        world.setBlockToAir(filler);
        world.newExplosion(null, filler.getX() + .5, filler.getY() + .5, filler.getZ() + .5, 2F, false, true);
    }
}
