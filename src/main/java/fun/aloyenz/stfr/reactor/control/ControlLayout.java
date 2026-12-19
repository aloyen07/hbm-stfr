package fun.aloyenz.stfr.reactor.control;

import java.util.List;

/** The first six channels follow EnumFacing order. */
public final class ControlLayout {

    private ControlLayout() {
    }

    public static final int FUEL_SIDES = 6;
    public static final int SUPPRESSION = 6;
    public static final int OFFSET = 7;
    public static final int PERMEABILITY = 8;
    public static final int LASERS = 9;
    public static final int VENT = 10;
    public static final int FLOW = 11;
    public static final int HEATER = 12;
    public static final List<String> ACTIONS = List.of("down", "up", "north", "south", "west", "east", "suppression",
            "offset", "permeability", "lasers", "vent", "flow", "heater");
    public static final int COUNT = ACTIONS.size();
}
