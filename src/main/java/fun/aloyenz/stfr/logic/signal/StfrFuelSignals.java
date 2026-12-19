package fun.aloyenz.stfr.logic.signal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.util.EnumFacing;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.reactor.StfrReactor;

final class StfrFuelSignals {

    private StfrFuelSignals() {
    }
    private static final EnumSet<StfrSignal> COMMANDS = EnumSet.of(StfrSignal.FUEL_SELECT_NEXT,
            StfrSignal.FUEL_SELECT_PREVIOUS, StfrSignal.FUEL_SELECTED_UP, StfrSignal.FUEL_SELECTED_DOWN,
            StfrSignal.FUEL_NORTH_UP, StfrSignal.FUEL_NORTH_DOWN, StfrSignal.FUEL_EAST_UP, StfrSignal.FUEL_EAST_DOWN,
            StfrSignal.FUEL_SOUTH_UP, StfrSignal.FUEL_SOUTH_DOWN, StfrSignal.FUEL_WEST_UP, StfrSignal.FUEL_WEST_DOWN,
            StfrSignal.FUEL_UPPER_UP, StfrSignal.FUEL_UPPER_DOWN, StfrSignal.FUEL_LOWER_UP, StfrSignal.FUEL_LOWER_DOWN);
    private static final EnumSet<StfrSignal> READINGS = EnumSet.of(StfrSignal.FUEL_INPUT_MIN, StfrSignal.FUEL_INPUT_MAX,
            StfrSignal.FUEL_INPUT_NORTH, StfrSignal.FUEL_INPUT_EAST, StfrSignal.FUEL_INPUT_SOUTH,
            StfrSignal.FUEL_INPUT_WEST, StfrSignal.FUEL_INPUT_UPPER, StfrSignal.FUEL_INPUT_LOWER);

    static boolean isFuel(StfrSignal signal) {
        return COMMANDS.contains(signal) || READINGS.contains(signal);
    }

    static boolean isCommand(StfrSignal signal) {
        return COMMANDS.contains(signal);
    }

    static StfrSignal[] append(BlockLogicDevice.Kind kind, StfrSignal[] existing) {
        List<StfrSignal> result = new ArrayList<>(Arrays.asList(existing));
        for (StfrSignal signal : StfrSignal.values())
            if (isFuel(signal) && isCommand(signal) == (kind == BlockLogicDevice.Kind.TRANSMITTER))
                result.add(signal);
        return result.toArray(new StfrSignal[0]);
    }

    private static EnumFacing direction(StfrSignal signal) {
        String name = signal.name();
        for (EnumFacing face : EnumFacing.VALUES) {
            String token = face == EnumFacing.UP ? "UPPER" : face == EnumFacing.DOWN ? "LOWER" : face.name();
            if (name.contains("_" + token))
                return face;
        }
        return null;
    }

    static String read(StfrSignal signal, StfrReactor reactor) {
        if (signal == StfrSignal.FUEL_INPUT_MIN)
            return reactor.minimumFuelInputLevel() + "%";
        if (signal == StfrSignal.FUEL_INPUT_MAX)
            return reactor.maximumFuelInputLevel() + "%";
        EnumFacing face = direction(signal);
        return reactor.fuelInputLevel(face == null ? reactor.selectedFuelDirection() : face) + "%";
    }

    static boolean send(StfrSignal signal, StfrReactor reactor) {
        if (signal == StfrSignal.FUEL_SELECT_NEXT || signal == StfrSignal.FUEL_SELECT_PREVIOUS)
            reactor.selectFuelDirection(signal == StfrSignal.FUEL_SELECT_NEXT ? 1 : -1);
        else {
            EnumFacing face = direction(signal);
            reactor.adjustFuelInputLevel(face == null ? reactor.selectedFuelDirection() : face,
                    signal.name().endsWith("_UP") ? 1 : -1);
        }
        return true;
    }
}
