package fun.aloyenz.stfr.logic.signal;

import static fun.aloyenz.stfr.logic.signal.StfrSignal.*;

import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;

final class SignalDispatcher {

    private SignalDispatcher() {
    }

    static boolean send(StfrSignal signal, StfrReactor reactor, World world) {
        if (reactor == null)
            return false;
        if (reactor.catastrophic() && signal != SSTB && signal != KEY && signal != BREAKERS && signal != SHUTDOWN
                && signal != CORE_COMPONENTS_NEXT && signal != CORE_COMPONENTS_PREVIOUS)
            return false;
        if (StfrFuelSignals.isCommand(signal))
            return StfrFuelSignals.send(signal, reactor);
        switch (signal) {
            case SECONDARY_FLOW_UP :
            case SECONDARY_FLOW_DOWN :
                reactor.resources().cooling().adjust(signal == SECONDARY_FLOW_UP ? 1 : -1);
                return true;
            case SECONDARY_HEATING :
                reactor.resources().cooling().holdHeating(world.getTotalWorldTime());
                return true;
            case SECONDARY_DRAIN :
                reactor.resources().cooling().holdDrain(world.getTotalWorldTime());
                return true;
            case CORE_COMPONENTS_NEXT :
                reactor.selectCompositionPage(1);
                return true;
            case CORE_COMPONENTS_PREVIOUS :
                reactor.selectCompositionPage(-1);
                return true;
            case KEY :
                reactor.setKeyOn(true);
                return true;
            case SSTB :
                reactor.setSstbOn(true);
                return true;
            case BREAKERS :
                reactor.setBreakersOn(true);
                return true;
            case PRIME :
                return reactor.prime();
            case CONFIRM :
                return reactor.confirm(world);
            case SHUTDOWN :
                return reactor.shutdown(world);
            case FUEL_FLOW_UP :
                reactor.adjustFuelInputLevel(1);
                return true;
            case FUEL_FLOW_DOWN :
                reactor.adjustFuelInputLevel(-1);
                return true;
            case OFFSET_UP :
                reactor.adjustOffset(1);
                return true;
            case OFFSET_DOWN :
                reactor.adjustOffset(-1);
                return true;
            case SUPPRESSION_UP :
                reactor.adjustSuppression(1);
                return true;
            case SUPPRESSION_DOWN :
                reactor.adjustSuppression(-1);
                return true;
            case LASERS_UP :
                reactor.adjustLasers(1);
                return true;
            case LASERS_DOWN :
                reactor.adjustLasers(-1);
                return true;
            case VENT_UP :
                reactor.adjustVent(1);
                return true;
            case VENT_DOWN :
                reactor.adjustVent(-1);
                return true;
            case PERMEABILITY_UP :
                reactor.adjustPermeability(1);
                return true;
            case PERMEABILITY_DOWN :
                reactor.adjustPermeability(-1);
                return true;
            default :
                return false;
        }
    }

    static void clear(StfrSignal signal, StfrReactor reactor) {
        if (reactor == null)
            return;
        switch (signal) {
            case KEY :
                reactor.setKeyOn(false);
                break;
            case SSTB :
                reactor.setSstbOn(false);
                break;
            case BREAKERS :
                reactor.setBreakersOn(false);
                break;
            default :
                break;
        }
    }
}
