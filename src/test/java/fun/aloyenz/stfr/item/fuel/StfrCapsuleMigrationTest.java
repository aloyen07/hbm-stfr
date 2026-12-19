package fun.aloyenz.stfr.item.fuel;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

class StfrCapsuleMigrationTest {

    @Test
    void replacesOnlyLegacyFuelNames() {
        for (String old : new String[]{"schrabidic", "balefire"}) {
            NBTTagCompound tag = new NBTTagCompound(), fluid = new NBTTagCompound();
            tag.setTag("Fluid", fluid);
            tag.setTag("hbmstfr", new NBTTagCompound());
            fluid.setString("FluidName", old);
            fluid.setInteger("Amount", 515);
            assertTrue(ItemFuelCapsule.migrateContents(tag));
            String expected = old.equals("balefire") ? "stfr_balefire_fuel" : "stfr_schrabidium_fuel";
            assertEquals(expected, fluid.getString("FluidName"));
            assertEquals(expected, tag.getCompoundTag("hbmstfr").getString("stfrFillType"));
            assertEquals(515, fluid.getInteger("Amount"));
            assertFalse(ItemFuelCapsule.migrateContents(tag));
        }
    }
}
