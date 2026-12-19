package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.fuel.StfrFuelInputs;

public class StfrFuelControlTest {

    @Test
    public void legacySaveSeedsAllSixInputs() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("fuelInputLevel", 67);
        StfrFuelInputs inputs = new StfrFuelInputs();
        inputs.readReactor(tag);
        for (EnumFacing face : EnumFacing.VALUES)
            assertEquals(67, inputs.get(face));
        inputs.adjust(EnumFacing.UP, 20);
        inputs.select(-1);
        tag.setTag("fuelInputs", inputs.write());
        StfrFuelInputs restored = new StfrFuelInputs();
        restored.readReactor(tag);
        assertEquals(87, restored.get(EnumFacing.UP));
        assertEquals(67, restored.get(EnumFacing.NORTH));
        assertEquals(EnumFacing.DOWN, restored.selected());
    }

    @Test
    public void commandAndTelemetryChannelsAreSeparated() {
        for (StfrSignal signal : StfrSignal.values()) {
            if (signal.ordinal() < StfrSignal.FUEL_SELECT_NEXT.ordinal()
                    || signal.ordinal() > StfrSignal.FUEL_INPUT_LOWER.ordinal())
                continue;
            boolean command = signal.ordinal() < StfrSignal.FUEL_INPUT_MIN.ordinal();
            assertEquals(command, signal.isCommand());
            assertEquals(command, signal.availableFor(BlockLogicDevice.Kind.TRANSMITTER));
            assertEquals(!command, signal.availableFor(BlockLogicDevice.Kind.RECEIVER));
        }
    }
}
