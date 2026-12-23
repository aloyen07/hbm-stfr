package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrShutdownFailureTimeline {

    static final List<Event> EVENTS = List.of(
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 300, "stfr.shut_fail.projection", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 600, "stfr.shut_fail.ineffective", 2),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 750, "stfr.shut_fail.restab_options", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 752, "", 0),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 753, "", 0),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 1200, "stfr.shut_fail.diameter", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 1350, "stfr.shut_fail.permeability", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 1650, "stfr.shut_fail.foreign", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 1950, "stfr.shut_fail.pressure", 2),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 2250, "stfr.shut_fail.reactivity", 2),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 2550, "stfr.shut_fail.fusion", 2),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 2850, "stfr.shut_fail.setpoint", 2),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 3150, "stfr.shut_fail.temp_fail", 1),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 4050, "stfr.shut_fail.monitoring_fail", 3),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, false, 4350, "stfr.shut_fail.instability", 4),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, true, 100, "stfr.shut_fail.restab_inject", 0),
            new Event(StfrReactor.RunState.SHUTDOWN_FAILURE, true, 400, "stfr.shut_fail.restab_overdrive", 2));
    static final List<TimedSound> SOUNDS = List.of();

    private StfrShutdownFailureTimeline() {
    }
}
