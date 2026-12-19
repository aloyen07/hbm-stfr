package fun.aloyenz.stfr.network;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice.Kind;
import fun.aloyenz.stfr.logic.monitor.StfrMonitorDisplay;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.tile.fluid.TileEntitySolidInjector.RedstoneMode;

class WireIdsTest {

    private static <T extends Enum<T>> void verify(String names, IntFunction<T> decode, ToIntFunction<T> encode) {
        String[] expected = names.split(" ");
        for (int id = 0; id < expected.length; id++) {
            T value = decode.apply(id);
            assertEquals(expected[id], value.name());
            assertEquals(id, encode.applyAsInt(value));
        }
        assertNull(decode.apply(-1));
        assertNull(decode.apply(256));
    }

    @Test
    void preservesStfrSignalIds() {
        verify("NONE KEY SSTB BREAKERS PRIME CONFIRM SHUTDOWN FUEL_FLOW_UP FUEL_FLOW_DOWN"
                + " TURBINES SEAL_FAILURES STATE STATE_TICKS FUEL_INPUT_LEVEL STATUS SYSTEMS"
                + " OFFSET_UP OFFSET_DOWN SUPPRESSION_UP SUPPRESSION_DOWN LASERS_UP LASERS_DOWN"
                + " VENT_UP VENT_DOWN PERMEABILITY_UP PERMEABILITY_DOWN OFFSET SUPPRESSION LASERS"
                + " VENT ROTOR_RPM CORE_ROTATION CORE_TEMPERATURE CASE_TEMPERATURE CORE_PRESSURE"
                + " SHIELD REACTION_POWER CORE_FUEL CORE_HELIUM4 FUEL_TYPE WATER STEAM LUBRICANT"
                + " PRODUCTS ENERGY FUEL_REMAINING PERMEABILITY CORE_RPM CASE_PRESSURE CASE_FUEL"
                + " CASE_HELIUM4 SHIELD_STRESS PRESSURE_STRESS SPIN_STRESS RIGIDITY_STRESS MSSR"
                + " REACTION_RATE HEAT_TRANSFER COOLING_RATE RADIATION CAPACITOR STEAM_BLOCKED"
                + " GENERATION DIGAMMA_ACTIVE DIGAMMA_COMPRESSION DIGAMMA_CHARGE POLONIUM YARONITE"
                + " FUEL_SELECT_NEXT FUEL_SELECT_PREVIOUS FUEL_SELECTED_UP FUEL_SELECTED_DOWN"
                + " FUEL_NORTH_UP FUEL_NORTH_DOWN FUEL_EAST_UP FUEL_EAST_DOWN FUEL_SOUTH_UP"
                + " FUEL_SOUTH_DOWN FUEL_WEST_UP FUEL_WEST_DOWN FUEL_UPPER_UP FUEL_UPPER_DOWN"
                + " FUEL_LOWER_UP FUEL_LOWER_DOWN FUEL_INPUT_MIN FUEL_INPUT_MAX FUEL_INPUT_NORTH"
                + " FUEL_INPUT_EAST FUEL_INPUT_SOUTH FUEL_INPUT_WEST FUEL_INPUT_UPPER"
                + " FUEL_INPUT_LOWER CORE_COMPONENTS_NEXT CORE_COMPONENTS_PREVIOUS SECONDARY_FLOW_UP"
                + " SECONDARY_FLOW_DOWN SECONDARY_HEATING SECONDARY_DRAIN SECONDARY_FLOW"
                + " SECONDARY_PASSABILITY SECONDARY_COLD SECONDARY_HOT SECONDARY_HEATER_ACTIVE"
                + " SECONDARY_DRAIN_ACTIVE THERMAL_BALANCE", StfrSignal::fromId, StfrSignal::getId);
        for (int id = 253; id <= 255; id++)
            assertNull(StfrSignal.fromId(id));
    }

    @Test
    void preservesStfrMonitorDisplayIds() {
        verify("TEXT REACTION REACTOR CORE FUEL_HORIZONTAL FUEL_VERTICAL COMPOSITION" + " THERMAL_BALANCE PRODUCTS",
                StfrMonitorDisplay::fromId, StfrMonitorDisplay::getId);
    }

    @Test
    void preservesKindIds() {
        verify("MAINFRAME TRANSMITTER RECEIVER MONITOR BREAKER ALARM CRASH_SUPPRESSOR PRIVILEGES"
                + " DETONATOR_CONNECTOR AUTOPILOT_1 AUTOPILOT_2 AUTOPILOT_3 DESTABILIZER", Kind::fromId, Kind::getId);
    }

    @Test
    void preservesRunStateIds() {
        verify("OFFLINE STARTUP STARTUP_CONFIRMED ONLINE SHUTDOWN STARTUP_FAILURE MELTDOWN"
                + " DETONATION OVERLOAD REACTION_LOSS REIGNITION UNDERLOAD MANUAL_RESTABILIZATION"
                + " STABILIZER_LOSS SHUTDOWN_FAILURE SELF_DESTRUCT TURBINE_OVERHEAT CORE_VAPORIZING", RunState::fromId,
                RunState::getId);
    }

    @Test
    void preservesInjectorModes() {
        assertEquals(0, RedstoneMode.IGNORE.getId());
        assertEquals(1, RedstoneMode.HIGH.getId());
        assertEquals(2, RedstoneMode.LOW.getId());
    }
}
