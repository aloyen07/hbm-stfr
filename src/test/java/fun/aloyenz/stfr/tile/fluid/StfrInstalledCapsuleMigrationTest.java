package fun.aloyenz.stfr.tile.fluid;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

class StfrInstalledCapsuleMigrationTest {

    private static NBTTagCompound slot(String item, String fluid, int amount) throws Exception {
        return JsonToNBT.getTagFromJson("{phase:2b,locked:1b,animationTicks:0,"
                + "injectionTarget:1234L,injectionClaim:456L,capsule:{id:\"hbmstfr:" + item + "\","
                + "Count:1b,Damage:1s,tag:{Fluid:{FluidName:\"" + fluid + "\",Amount:" + amount
                + "},hbmstfr:{stfrFillType:\"" + fluid + "\",stfrFillGrade:5b}}}}");
    }

    @Test
    void loadedSlotsKeepTheirLatchVolumeGradeAndInjectionClaim() throws Exception {
        for (String item : new String[]{"fuel_capsule", "magnetic_fuel_capsule"}) {
            int amount = item.equals("fuel_capsule") ? 99158 : 15600;
            for (String old : new String[]{"schrabidic", "balefire"}) {
                String replacement = old.equals("schrabidic") ? "stfr_schrabidium_fuel" : "stfr_balefire_fuel";
                NBTTagCompound saved = slot(item, old, amount);
                assertTrue(TileEntityFuelSlot.migrateInstalledCapsule(saved));
                assertEquals(slot(item, replacement, amount), saved);
                assertFalse(TileEntityFuelSlot.migrateInstalledCapsule(saved));
            }
        }
    }

    @Test
    void ignoresUnrelatedItemsAndFuels() throws Exception {
        for (NBTTagCompound saved : new NBTTagCompound[]{slot("fuel_capsule", "deuterium", 400),
                slot("other", "balefire", 400), new NBTTagCompound()}) {
            NBTTagCompound before = saved.copy();
            assertFalse(TileEntityFuelSlot.migrateInstalledCapsule(saved));
            assertEquals(before, saved);
        }
    }
}
