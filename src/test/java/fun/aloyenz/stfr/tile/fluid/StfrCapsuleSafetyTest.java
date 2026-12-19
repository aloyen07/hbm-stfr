package fun.aloyenz.stfr.tile.fluid;

import static org.junit.jupiter.api.Assertions.*;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.test.StfrDeviceTestWorld;

final class StfrCapsuleSafetyTest {

    private static final class EffectsWorld extends StfrDeviceTestWorld {

        int explosions;
        float strength;
        boolean fire, terrain;
        @Override
        public boolean setBlockToAir(BlockPos pos) {
            return destroyBlock(pos, false);
        }

        @Override
        public Explosion newExplosion(Entity source, double x, double y, double z, float strength, boolean fire,
                boolean terrain) {
            explosions++;
            this.strength = strength;
            this.fire = fire;
            this.terrain = terrain;
            return null;
        }
    }

    @Test
    void destroysCapsuleAndFillerWithoutDroppingContents() {
        Bootstrap.register();
        EffectsWorld world = new EffectsWorld();
        BlockPos fillerPos = BlockPos.ORIGIN;
        TileEntityFuelSlot slot = new TileEntityFuelSlot();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("capsule", new ItemStack(Items.STICK).writeToNBT(new NBTTagCompound()));
        slot.readFromNBT(tag);
        world.put(fillerPos.up(), Blocks.DISPENSER.getDefaultState(), slot);
        world.put(fillerPos, Blocks.DISPENSER.getDefaultState(), new TileEntityCapsuleFiller());
        StfrCapsuleSafety.explode(world, fillerPos, slot);
        assertTrue(slot.getCapsule().isEmpty());
        assertTrue(world.broken.contains(fillerPos));
        assertTrue(world.broken.contains(fillerPos.up()));
        assertTrue(world.drops.isEmpty());
        assertEquals(1, world.explosions);
        assertEquals(2F, world.strength);
        assertFalse(world.fire);
        assertTrue(world.terrain);
    }

    @Test
    void ordinaryFillerExplodesOnlyOnActualAntimatterTransferAndOnlyOnce() {
        Bootstrap.register();
        FluidType original = Fluids.AMAT;
        try {
            Fluids.AMAT = new FluidType("TEST_CAPSULE_AMAT", 0, 0, 0, 0, EnumSymbol.ANTIMATTER);
            EffectsWorld world = new EffectsWorld();
            TileEntityCapsuleFiller filler = new TileEntityCapsuleFiller();
            world.put(BlockPos.ORIGIN, Blocks.DISPENSER.getDefaultState(), filler);
            assertEquals(1000, filler.getDemand(Fluids.AMAT, 0));
            assertEquals(0, world.explosions);
            assertEquals(0, filler.transferFluid(Fluids.AMAT, 0, 0));
            assertEquals(0, world.explosions);
            assertEquals(0, filler.transferFluid(Fluids.AMAT, 0, 1));
            assertEquals(1, world.explosions);
            assertEquals(1, filler.transferFluid(Fluids.AMAT, 0, 1));
            assertEquals(1, world.explosions);
        } finally {
            Fluids.AMAT = original;
        }
    }
}
