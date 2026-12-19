package fun.aloyenz.stfr.logic.monitor;

import java.util.Locale;

import fun.aloyenz.stfr.network.WireIds;

public enum StfrMonitorDisplay {

    TEXT(0),
    REACTION(1),
    REACTOR(2),
    CORE(3),
    FUEL_HORIZONTAL(4),
    FUEL_VERTICAL(5),
    COMPOSITION(6),
    THERMAL_BALANCE(7),
    PRODUCTS(8);

    private final int id;
    private static final StfrMonitorDisplay[] BY_ID = WireIds.index(values(), StfrMonitorDisplay::getId, 256);

    StfrMonitorDisplay(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static StfrMonitorDisplay fromId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }

    public String translationKey() {
        return "gui.hbmstfr.monitor.display." + name().toLowerCase(Locale.ROOT);
    }

    public static StfrMonitorDisplay read(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return TEXT;
        }
    }
}
