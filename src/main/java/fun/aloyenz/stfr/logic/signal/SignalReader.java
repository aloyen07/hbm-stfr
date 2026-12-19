package fun.aloyenz.stfr.logic.signal;

import java.util.Locale;

import fun.aloyenz.stfr.reactor.StfrReactor;

final class SignalReader {

    private SignalReader() {
    }

    static String read(StfrSignal signal, StfrReactor reactor) {
        if (reactor == null)
            return "NO REACTOR";
        if (StfrFuelSignals.isFuel(signal))
            return StfrFuelSignals.read(signal, reactor);
        var loop = reactor.resources().cooling();
        switch (signal) {
            case SECONDARY_FLOW :
                return loop.flow() + "%";
            case SECONDARY_PASSABILITY :
                return loop.passability() + "%";
            case SECONDARY_COLD :
                return Integer.toString(loop.coldAmount());
            case SECONDARY_HOT :
                return Integer.toString(loop.hotAmount());
            case SECONDARY_HEATER_ACTIVE :
                return bool(loop.heating());
            case SECONDARY_DRAIN_ACTIVE :
                return bool(loop.draining());
            case THERMAL_BALANCE :
                return format(loop.balance());
            default :
                return readControls(signal, reactor);
        }
    }

    private static String readControls(StfrSignal signal, StfrReactor reactor) {
        switch (signal) {
            case KEY :
                return String.valueOf(reactor.keyOn());
            case SSTB :
                return String.valueOf(reactor.sstbOn());
            case BREAKERS :
                return String.valueOf(reactor.breakersOn());
            case FUEL_TYPE :
                return reactor.core().fuelLabel();
            case OFFSET :
                return Integer.toString(reactor.offset());
            case SUPPRESSION :
                return reactor.suppression() + "%";
            case LASERS :
                return reactor.lasers() + "%";
            case VENT :
                return reactor.vent() + "%";
            case PERMEABILITY :
                return reactor.permeability() + "%";
            case ROTOR_RPM :
                return format(reactor.rotorRpm());
            default :
                return readCore(signal, reactor);
        }
    }

    private static String readCore(StfrSignal signal, StfrReactor reactor) {
        switch (signal) {
            case CORE_ROTATION :
                return format(reactor.telemetry(reactor.core().rotation(), 1));
            case CORE_RPM :
                return format(reactor.telemetry(reactor.core().rotation() / 1000D, 2));
            case CORE_TEMPERATURE :
                return format(reactor.telemetry(reactor.core().coreTemperature(), 3));
            case CASE_TEMPERATURE :
                return format(reactor.telemetry(reactor.core().caseTemperature(), 4));
            case CORE_PRESSURE :
                return format(reactor.telemetry(reactor.core().pressure(), 5));
            case CASE_PRESSURE :
                return format(reactor.telemetry(reactor.core().casePressure(), 6));
            case SHIELD :
                return format(reactor.telemetry(reactor.core().shield(), 7)) + "%";
            case REACTION_POWER :
                return format(reactor.telemetry(reactor.core().reactionPower(), 8));
            case CORE_FUEL :
                return format(reactor.telemetry(reactor.core().coreFuel(), 9));
            case CORE_HELIUM4 :
                return format(reactor.telemetry(reactor.core().coreHelium4(), 10));
            case CASE_FUEL :
                return format(reactor.core().caseFuel());
            case CASE_HELIUM4 :
                return format(reactor.core().caseHelium4());
            case SHIELD_STRESS :
                return format(reactor.telemetry(reactor.core().shieldStress(), 11)) + "%";
            case PRESSURE_STRESS :
                return format(reactor.core().pressureStress()) + "%";
            case SPIN_STRESS :
                return format(reactor.core().spinStress()) + "%";
            case RIGIDITY_STRESS :
                return format(reactor.core().rigidityStress()) + "%";
            case MSSR :
                return format(reactor.core().mssr()) + "%";
            case REACTION_RATE :
                return format(reactor.telemetry(reactor.core().reactionRate(), 12));
            case HEAT_TRANSFER :
                return format(reactor.core().heatTransferRate());
            case COOLING_RATE :
                return format(reactor.core().coolingRate());
            case RADIATION :
                return format(reactor.core().radiation());
            default :
                return readResources(signal, reactor);
        }
    }

    private static String readResources(StfrSignal signal, StfrReactor reactor) {
        switch (signal) {
            case CAPACITOR :
                return format(reactor.core().capacitor()) + "%";
            case STEAM_BLOCKED :
                return String.valueOf(reactor.core().steamBlocked());
            case WATER :
                return Long.toString(reactor.resources().water().getFill());
            case STEAM :
                return Long.toString(reactor.resources().steam().getFill());
            case LUBRICANT :
                return Long.toString(reactor.resources().lubricant().getFill());
            case PRODUCTS :
                return Long.toString(reactor.resources().products().amount());
            case ENERGY :
                return Long.toString(reactor.resources().energy());
            case GENERATION :
                return Long.toString(reactor.generatedPower());
            case DIGAMMA_ACTIVE :
                return String.valueOf(reactor.digammaActive());
            case DIGAMMA_COMPRESSION :
                return format(reactor.destabilizerCompression() * 100D) + "%";
            case DIGAMMA_CHARGE :
                return format(reactor.digammaCharge() / 1_000_000D) + " MHE";
            case POLONIUM :
                return format(reactor.poloniumMb()) + " mB";
            case YARONITE :
                return Integer.toString(reactor.resources().yaronite().getFill()) + " mB";
            case FUEL_REMAINING :
                return Long.toString(reactor.fuelRemaining());
            default :
                return readStatus(signal, reactor);
        }
    }

    private static String readStatus(StfrSignal signal, StfrReactor reactor) {
        switch (signal) {
            case TURBINES :
                return reactor.workingTurbines() + "/6";
            case SEAL_FAILURES :
                return String.valueOf(reactor.sealFailures());
            case STATE :
                return reactor.runState().name();
            case STATE_TICKS :
                return String.valueOf(reactor.stateTicks());
            case FUEL_INPUT_LEVEL :
                return reactor.fuelInputLevel() + "%";
            case STATUS :
                return reactor.runState().name() + " " + reactor.stateTicks() + "t";
            case SYSTEMS :
                return "K:" + bool(reactor.keyOn()) + " B:" + bool(reactor.breakersOn());
            case FUEL_FLOW_UP :
            case FUEL_FLOW_DOWN :
                return reactor.fuelInputLevel() + "%";
            default :
                return "--";
        }
    }

    private static String bool(boolean value) {
        return value ? "ON" : "OFF";
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
