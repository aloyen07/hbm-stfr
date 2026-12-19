package fun.aloyenz.stfr.item.fuel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.test.StfrDeviceTestWorld;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;

final class StfrCapsuleLatchTest {

    @Test
    void oneOpeningRollInFiveAndEveryClosingRollPreserveContents() {
        Bootstrap.register();
        for (ItemFuelCapsule item : new ItemFuelCapsule[]{new ItemFuelCapsule(), new ItemMagneticFuelCapsule()}) {
            int opened = 0;
            for (int roll = 0; roll < 5; roll++) {
                ItemStack stack = new ItemStack(item);
                NBTTagCompound contents = new NBTTagCompound();
                contents.setInteger("stfrFillGrade", 4);
                stack.setTagCompound(contents.copy());
                if (ItemFuelCapsule.tryLatch(stack, roll))
                    opened++;
                assertEquals(roll == 0, ItemFuelCapsule.isOpen(stack));
                stack.setItemDamage(1);
                assertTrue(ItemFuelCapsule.tryLatch(stack, roll));
                assertFalse(ItemFuelCapsule.isOpen(stack));
                assertEquals(contents, stack.getTagCompound());
            }
            assertEquals(1, opened);
        }
    }

    @Test
    void openDropMustBeClosedBeforeReinsertion() {
        Bootstrap.register();
        StfrDeviceTestWorld world = new StfrDeviceTestWorld() {

            @Override
            public BlockPos getSpawnPoint() {
                return BlockPos.ORIGIN;
            }
        };
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "test")) {

            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        TileEntityFuelSlot slot = new TileEntityFuelSlot();
        slot.setWorld(world);
        ItemStack dropped = new ItemStack(new ItemFuelCapsule(), 1, 1);
        player.setHeldItem(EnumHand.MAIN_HAND, dropped);
        assertTrue(slot.activate(player, EnumHand.MAIN_HAND));
        assertTrue(slot.getCapsule().isEmpty());
        assertEquals(TileEntityFuelSlot.EMPTY, slot.getPhase());
        assertEquals(1, dropped.getCount());
        assertTrue(ItemFuelCapsule.isOpen(dropped));

        player.setSneaking(true);
        assertEquals(EnumActionResult.SUCCESS, dropped.useItemRightClick(world, player, EnumHand.MAIN_HAND).getType());
        assertFalse(ItemFuelCapsule.isOpen(dropped));
        player.setSneaking(false);
        assertTrue(slot.activate(player, EnumHand.MAIN_HAND));
        assertEquals(TileEntityFuelSlot.INSERTING, slot.getPhase());
        assertFalse(slot.getCapsule().isEmpty());
        assertTrue(player.getHeldItem(EnumHand.MAIN_HAND).isEmpty());
    }
}
