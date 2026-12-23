package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrOverloadTimeline {

    static final List<Event> EVENTS = List.of(
            new Event(StfrReactor.RunState.OVERLOAD, false, 20, "stfr.overload.overdrive", 3),
            new Event(StfrReactor.RunState.OVERLOAD, false, 320, "stfr.overload.restab_options", 1),
            new Event(StfrReactor.RunState.OVERLOAD, false, 321, "", 0),
            new Event(StfrReactor.RunState.OVERLOAD, false, 820, "stfr.overload.plasma", 3),
            new Event(StfrReactor.RunState.OVERLOAD, false, 1220, "stfr.overload.field", 3));
    static final List<TimedSound> SOUNDS = List.of();

    private StfrOverloadTimeline() {
    }
}
