package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.fuel.StfrFuelInputs;

public class StfrFuelInputsTest {

    @Test
    public void globalControlPreservesDifferencesUntilClamped() {
        StfrFuelInputs inputs = new StfrFuelInputs();
        inputs.setAll(50);
        inputs.adjust(EnumFacing.NORTH, 40);
        inputs.adjustAll(20);
        assertEquals(100, inputs.get(EnumFacing.NORTH));
        assertEquals(70, inputs.get(EnumFacing.SOUTH));
        inputs.adjustAll(100);
        for (EnumFacing face : EnumFacing.VALUES)
            assertEquals(100, inputs.get(face));
        inputs.adjustAll(-200);
        for (EnumFacing face : EnumFacing.VALUES)
            assertEquals(0, inputs.get(face));
    }

    @Test
    public void onlyInstalledSlotsContributeToStatistics() {
        StfrFuelInputs inputs = new StfrFuelInputs();
        inputs.setAll(20);
        inputs.adjust(EnumFacing.UP, 80);
        assertEquals(20, inputs.average());
        inputs.supported((1 << EnumFacing.NORTH.getIndex()) | (1 << EnumFacing.UP.getIndex()));
        assertEquals(60, inputs.average());
        assertEquals(20, inputs.minimum());
        assertEquals(100, inputs.maximum());
        inputs.supported(0);
        assertEquals(0, inputs.average());
        assertEquals(0, inputs.minimum());
        assertEquals(0, inputs.maximum());
        assertEquals(100, inputs.get(EnumFacing.UP));
    }

    @Test
    public void selectionIncludesEveryDirectionAndSurvivesSaving() {
        StfrFuelInputs inputs = new StfrFuelInputs();
        EnumFacing[] order = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.UP,
                EnumFacing.DOWN};
        for (EnumFacing face : order) {
            assertEquals(face, inputs.selected());
            inputs.select(1);
        }
        inputs.select(-1);
        inputs.adjust(EnumFacing.DOWN, 37);
        StfrFuelInputs restored = new StfrFuelInputs();
        restored.read(inputs.write());
        assertEquals(EnumFacing.DOWN, restored.selected());
        assertEquals(37, restored.get(EnumFacing.DOWN));
    }

    @Test
    public void malformedSavedValuesAreClamped() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("north", 200);
        tag.setInteger("south", -2);
        tag.setInteger("selected", -1);
        StfrFuelInputs inputs = new StfrFuelInputs();
        inputs.read(tag);
        assertEquals(100, inputs.get(EnumFacing.NORTH));
        assertEquals(0, inputs.get(EnumFacing.SOUTH));
        assertEquals(EnumFacing.DOWN, inputs.selected());
    }
}
