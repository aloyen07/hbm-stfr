package fun.aloyenz.stfr.client.gui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.signal.StfrSignal;

class TransmitterGroupTest {

    @Test
    void everyAssignableCommandHasOneMenuEntry() {
        var visible = EnumSet.of(StfrSignal.NONE);
        for (var group : TransmitterGroup.values())
            for (var signal : group.commands)
                assertTrue(visible.add(signal), signal.name());
        assertEquals(EnumSet.copyOf(List.of(StfrSignal.choicesFor(BlockLogicDevice.Kind.TRANSMITTER))), visible);
        assertEquals(List.of(StfrSignal.SECONDARY_FLOW_UP, StfrSignal.SECONDARY_FLOW_DOWN, StfrSignal.SECONDARY_HEATING,
                StfrSignal.SECONDARY_DRAIN), TransmitterGroup.COOLING.commands);
    }
}
