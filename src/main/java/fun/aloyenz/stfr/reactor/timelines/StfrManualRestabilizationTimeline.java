package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrManualRestabilizationTimeline {

    static final List<Event> EVENTS = List.of(
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 10, "stfr.manual_restab.attempt_aux_shield",
                    1),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 340, "stfr.manual_restab.aux_shield_formed",
                    1),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 350, "stfr.manual_restab.disconnect_panel",
                    1),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 1300, "stfr.manual_restab.fail_in_2m", 2),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 2510, "stfr.manual_restab.fail_in_60s", 2),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 3110, "stfr.manual_restab.fail_in_30s", 2),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 3510, "stfr.manual_restab.fail_in_10s", 2),
            new Event(StfrReactor.RunState.MANUAL_RESTABILIZATION, false, 3610, "", 2));
    static final List<TimedSound> SOUNDS = List.of();

    private StfrManualRestabilizationTimeline() {
    }
}
