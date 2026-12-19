package fun.aloyenz.stfr.client.gui;

import static fun.aloyenz.stfr.logic.signal.StfrSignal.*;

import java.util.List;

import fun.aloyenz.stfr.logic.signal.StfrSignal;

enum TransmitterGroup {

    CONTROL("control", KEY, SSTB),
    PLASMA("plasma", OFFSET_UP, OFFSET_DOWN, SUPPRESSION_UP, SUPPRESSION_DOWN, LASERS_UP, LASERS_DOWN, VENT_UP,
            VENT_DOWN, PERMEABILITY_UP, PERMEABILITY_DOWN),
    FUEL("fuel", FUEL_FLOW_UP, FUEL_FLOW_DOWN, FUEL_SELECT_NEXT, FUEL_SELECT_PREVIOUS, FUEL_SELECTED_UP,
            FUEL_SELECTED_DOWN),
    STABILIZERS("stabilizers", FUEL_NORTH_UP, FUEL_NORTH_DOWN, FUEL_EAST_UP, FUEL_EAST_DOWN, FUEL_SOUTH_UP,
            FUEL_SOUTH_DOWN, FUEL_WEST_UP, FUEL_WEST_DOWN, FUEL_UPPER_UP, FUEL_UPPER_DOWN, FUEL_LOWER_UP,
            FUEL_LOWER_DOWN),
    COOLING("cooling", SECONDARY_FLOW_UP, SECONDARY_FLOW_DOWN, SECONDARY_HEATING, SECONDARY_DRAIN),
    DISPLAY("display", CORE_COMPONENTS_NEXT, CORE_COMPONENTS_PREVIOUS);

    final String key;
    final List<StfrSignal> commands;

    TransmitterGroup(String name, StfrSignal... commands) {
        this.key = "gui.hbmstfr.signal.group." + name;
        this.commands = List.of(commands);
    }
}
