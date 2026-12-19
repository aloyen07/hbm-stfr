package fun.aloyenz.stfr.logic.signal;

import java.util.Locale;

import net.minecraft.world.World;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.network.WireIds;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingLoop;

/** Logical channel selected independently for each face of a device. */
public enum StfrSignal {

    NONE(0),
    KEY(1),
    SSTB(2),
    BREAKERS(3),
    PRIME(4),
    CONFIRM(5),
    SHUTDOWN(6),
    FUEL_FLOW_UP(7),
    FUEL_FLOW_DOWN(8),
    TURBINES(9),
    SEAL_FAILURES(10),
    STATE(11),
    STATE_TICKS(12),
    FUEL_INPUT_LEVEL(13),
    STATUS(14),
    SYSTEMS(15),
    OFFSET_UP(16),
    OFFSET_DOWN(17),
    SUPPRESSION_UP(18),
    SUPPRESSION_DOWN(19),
    LASERS_UP(20),
    LASERS_DOWN(21),
    VENT_UP(22),
    VENT_DOWN(23),
    PERMEABILITY_UP(24),
    PERMEABILITY_DOWN(25),
    OFFSET(26),
    SUPPRESSION(27),
    LASERS(28),
    VENT(29),
    ROTOR_RPM(30),
    CORE_ROTATION(31),
    CORE_TEMPERATURE(32),
    CASE_TEMPERATURE(33),
    CORE_PRESSURE(34),
    SHIELD(35),
    REACTION_POWER(36),
    CORE_FUEL(37),
    CORE_HELIUM4(38),
    FUEL_TYPE(39),
    WATER(40),
    STEAM(41),
    LUBRICANT(42),
    PRODUCTS(43),
    ENERGY(44),
    FUEL_REMAINING(45),
    PERMEABILITY(46),
    CORE_RPM(47),
    CASE_PRESSURE(48),
    CASE_FUEL(49),
    CASE_HELIUM4(50),
    SHIELD_STRESS(51),
    PRESSURE_STRESS(52),
    SPIN_STRESS(53),
    RIGIDITY_STRESS(54),
    MSSR(55),
    REACTION_RATE(56),
    HEAT_TRANSFER(57),
    COOLING_RATE(58),
    RADIATION(59),
    CAPACITOR(60),
    STEAM_BLOCKED(61),
    GENERATION(62),
    DIGAMMA_ACTIVE(63),
    DIGAMMA_COMPRESSION(64),
    DIGAMMA_CHARGE(65),
    POLONIUM(66),
    YARONITE(67),
    FUEL_SELECT_NEXT(68),
    FUEL_SELECT_PREVIOUS(69),
    FUEL_SELECTED_UP(70),
    FUEL_SELECTED_DOWN(71),
    FUEL_NORTH_UP(72),
    FUEL_NORTH_DOWN(73),
    FUEL_EAST_UP(74),
    FUEL_EAST_DOWN(75),
    FUEL_SOUTH_UP(76),
    FUEL_SOUTH_DOWN(77),
    FUEL_WEST_UP(78),
    FUEL_WEST_DOWN(79),
    FUEL_UPPER_UP(80),
    FUEL_UPPER_DOWN(81),
    FUEL_LOWER_UP(82),
    FUEL_LOWER_DOWN(83),
    FUEL_INPUT_MIN(84),
    FUEL_INPUT_MAX(85),
    FUEL_INPUT_NORTH(86),
    FUEL_INPUT_EAST(87),
    FUEL_INPUT_SOUTH(88),
    FUEL_INPUT_WEST(89),
    FUEL_INPUT_UPPER(90),
    FUEL_INPUT_LOWER(91),
    CORE_COMPONENTS_NEXT(92),
    CORE_COMPONENTS_PREVIOUS(93),
    SECONDARY_FLOW_UP(94),
    SECONDARY_FLOW_DOWN(95),
    SECONDARY_HEATING(96),
    SECONDARY_DRAIN(97),
    SECONDARY_FLOW(98),
    SECONDARY_PASSABILITY(99),
    SECONDARY_COLD(100),
    SECONDARY_HOT(101),
    SECONDARY_HEATER_ACTIVE(102),
    SECONDARY_DRAIN_ACTIVE(103),
    THERMAL_BALANCE(104);

    private final int id;
    // 253 through 255 are reserved for packet commands.
    private static final StfrSignal[] BY_ID = WireIds.index(values(), StfrSignal::getId, 253);

    StfrSignal(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static StfrSignal fromId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }

    public enum ValueType {

        BOOLEAN,
        NUMBER,
        PERCENT,
        COMMAND,
        ALARM
    }

    public static StfrSignal[] coolingOutputs() {
        return new StfrSignal[]{NONE, SECONDARY_FLOW, SECONDARY_PASSABILITY, SECONDARY_COLD, SECONDARY_HOT,
                SECONDARY_HEATER_ACTIVE, SECONDARY_DRAIN_ACTIVE, THERMAL_BALANCE};
    }

    public boolean heldControl() {
        return this == SECONDARY_HEATING || this == SECONDARY_DRAIN;
    }

    public int coolingPower(StfrReactor reactor) {
        if (reactor == null)
            return 0;
        var loop = reactor.resources().cooling();
        return switch (this) {
            case SECONDARY_FLOW -> level(loop.flow(), 100);
            case SECONDARY_PASSABILITY -> level(loop.passability(), 100);
            case SECONDARY_COLD -> level(loop.coldAmount(), StfrCoolingLoop.CAPACITY);
            case SECONDARY_HOT -> level(loop.hotAmount(), StfrCoolingLoop.CAPACITY);
            case SECONDARY_HEATER_ACTIVE -> loop.heating() ? 15 : 0;
            case SECONDARY_DRAIN_ACTIVE -> loop.draining() ? 15 : 0;
            case THERMAL_BALANCE -> Math.abs(loop.balance()) < .01 ? 8 : loop.balance() > 0 ? 15 : 1;
            default -> 0;
        };
    }

    static int level(int value, int capacity) {
        return value == 0 ? 0 : 1 + value * 14 / capacity;
    }

    public ValueType valueType() {
        if (heldControl())
            return ValueType.BOOLEAN;
        if (this == CORE_COMPONENTS_NEXT || this == CORE_COMPONENTS_PREVIOUS)
            return ValueType.COMMAND;
        if (StfrFuelSignals.isFuel(this))
            return StfrFuelSignals.isCommand(this) ? ValueType.COMMAND : ValueType.PERCENT;
        switch (this) {
            case KEY :
            case SSTB :
            case BREAKERS :
                return ValueType.BOOLEAN;
            case SECONDARY_FLOW :
            case SECONDARY_PASSABILITY :
                return ValueType.PERCENT;
            case SECONDARY_HEATER_ACTIVE :
            case SECONDARY_DRAIN_ACTIVE :
                return ValueType.BOOLEAN;
            case SECONDARY_FLOW_UP :
            case SECONDARY_FLOW_DOWN :
            case PRIME :
            case CONFIRM :
            case SHUTDOWN :
            case FUEL_FLOW_UP :
            case FUEL_FLOW_DOWN :
            case OFFSET_UP :
            case OFFSET_DOWN :
            case SUPPRESSION_UP :
            case SUPPRESSION_DOWN :
            case LASERS_UP :
            case LASERS_DOWN :
            case VENT_UP :
            case VENT_DOWN :
            case PERMEABILITY_UP :
            case PERMEABILITY_DOWN :
                return ValueType.COMMAND;
            case FUEL_INPUT_LEVEL :
            case SHIELD :
            case SUPPRESSION :
            case LASERS :
            case VENT :
            case PERMEABILITY :
            case SHIELD_STRESS :
            case PRESSURE_STRESS :
            case SPIN_STRESS :
            case RIGIDITY_STRESS :
            case MSSR :
                return ValueType.PERCENT;
            case SEAL_FAILURES :
                return ValueType.ALARM;
            default :
                return ValueType.NUMBER;
        }
    }

    /** Inputs which are real, player-accessible external controls today. */
    public boolean isCommand() {
        if (heldControl() || this == SECONDARY_FLOW_UP || this == SECONDARY_FLOW_DOWN)
            return true;
        if (this == CORE_COMPONENTS_NEXT || this == CORE_COMPONENTS_PREVIOUS)
            return true;
        if (StfrFuelSignals.isCommand(this))
            return true;
        switch (this) {
            case KEY :
            case SSTB :
            case FUEL_FLOW_UP :
            case FUEL_FLOW_DOWN :
            case OFFSET_UP :
            case OFFSET_DOWN :
            case SUPPRESSION_UP :
            case SUPPRESSION_DOWN :
            case LASERS_UP :
            case LASERS_DOWN :
            case VENT_UP :
            case VENT_DOWN :
            case PERMEABILITY_UP :
            case PERMEABILITY_DOWN :
                return true;
            default :
                return false;
        }
    }

    public static StfrSignal[] choicesFor(BlockLogicDevice.Kind kind) {
        if (kind == BlockLogicDevice.Kind.TRANSMITTER) {
            return StfrFuelSignals.append(kind,
                    new StfrSignal[]{NONE, KEY, SSTB, FUEL_FLOW_UP, FUEL_FLOW_DOWN, OFFSET_UP, OFFSET_DOWN,
                            SUPPRESSION_UP, SUPPRESSION_DOWN, LASERS_UP, LASERS_DOWN, VENT_UP, VENT_DOWN,
                            PERMEABILITY_UP, PERMEABILITY_DOWN, CORE_COMPONENTS_NEXT, CORE_COMPONENTS_PREVIOUS,
                            SECONDARY_FLOW_UP, SECONDARY_FLOW_DOWN, SECONDARY_HEATING, SECONDARY_DRAIN});
        }
        return StfrFuelSignals.append(kind,
                new StfrSignal[]{NONE, STATUS, SYSTEMS, TURBINES, SEAL_FAILURES, FUEL_INPUT_LEVEL, OFFSET, ROTOR_RPM,
                        CORE_ROTATION, CORE_TEMPERATURE, CASE_TEMPERATURE, CORE_PRESSURE, SHIELD, REACTION_POWER,
                        CORE_FUEL, CORE_HELIUM4, FUEL_TYPE, WATER, STEAM, LUBRICANT, PRODUCTS, ENERGY, FUEL_REMAINING,
                        PERMEABILITY, CORE_RPM, CASE_PRESSURE, CASE_FUEL, CASE_HELIUM4, SHIELD_STRESS, PRESSURE_STRESS,
                        SPIN_STRESS, RIGIDITY_STRESS, MSSR, REACTION_RATE, HEAT_TRANSFER, COOLING_RATE, RADIATION,
                        CAPACITOR, STEAM_BLOCKED, GENERATION, DIGAMMA_ACTIVE, DIGAMMA_COMPRESSION, DIGAMMA_CHARGE,
                        POLONIUM, YARONITE, SECONDARY_FLOW, SECONDARY_PASSABILITY, SECONDARY_COLD, SECONDARY_HOT,
                        SECONDARY_HEATER_ACTIVE, SECONDARY_DRAIN_ACTIVE, THERMAL_BALANCE});
    }

    public boolean availableFor(BlockLogicDevice.Kind kind) {
        for (StfrSignal candidate : choicesFor(kind))
            if (candidate == this)
                return true;
        return false;
    }

    public String translationKey() {
        return "signal.hbmstfr." + name().toLowerCase(Locale.ROOT);
    }

    public int color(StfrReactor reactor) {
        if (reactor == null)
            return 0xFF5555;
        switch (this) {
            case SEAL_FAILURES :
                return reactor.sealFailures() == 0 ? 0x77E893 : 0xFF5555;
            case TURBINES :
                return reactor.workingTurbines() == 6 ? 0x77E893 : reactor.workingTurbines() >= 2 ? 0xFFD76A : 0xFF5555;
            case STATE :
                return reactor.runState() == StfrReactor.RunState.ONLINE
                        ? 0x77E893
                        : reactor.runState() == StfrReactor.RunState.OFFLINE ? 0xA0A0A0 : 0xFFD76A;
            case STATUS :
                return reactor.runState() == StfrReactor.RunState.ONLINE
                        ? 0x77E893
                        : reactor.runState() == StfrReactor.RunState.OFFLINE ? 0xA0A0A0 : 0xFFD76A;
            case SYSTEMS :
                return reactor.keyOn() && reactor.breakersOn() ? 0x77E893 : 0xFFD76A;
            case SHIELD_STRESS :
                return reactor.core().shieldStress() >= 100
                        ? 0xFF5555
                        : reactor.core().shieldStress() >= 85 ? 0xFFD76A : 0x77E893;
            case FUEL_INPUT_LEVEL :
            case FUEL_FLOW_UP :
            case FUEL_FLOW_DOWN :
            case PERMEABILITY :
            case PERMEABILITY_UP :
            case PERMEABILITY_DOWN :
                return 0x7DDCFF;
            case KEY :
                return reactor.keyOn() ? 0x77E893 : 0xA0A0A0;
            case SSTB :
                return reactor.sstbOn() ? 0x77E893 : 0xA0A0A0;
            case BREAKERS :
                return reactor.breakersOn() ? 0x77E893 : 0xA0A0A0;
            default :
                return 0xF4F4F4;
        }
    }

    public String read(StfrReactor reactor) {
        return SignalReader.read(this, reactor);
    }

    public boolean send(StfrReactor reactor, World world) {
        return SignalDispatcher.send(this, reactor, world);
    }

    public void clear(StfrReactor reactor) {
        SignalDispatcher.clear(this, reactor);
    }
}
