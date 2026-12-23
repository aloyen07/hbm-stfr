package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrSelfDestructTimeline {

    static final List<Event> EVENTS = List.of(new Event(StfrReactor.RunState.SELF_DESTRUCT, false, 100, "", 2),
            new Event(StfrReactor.RunState.SELF_DESTRUCT, false, 2405, "", 3),
            new Event(StfrReactor.RunState.SELF_DESTRUCT, false, 2800, "", 3),
            new Event(StfrReactor.RunState.SELF_DESTRUCT, false, 3360, "", 4),
            new Event(StfrReactor.RunState.SELF_DESTRUCT, false, 3700, "", 5));
    static final List<TimedSound> SOUNDS = List.of(
            new TimedSound(StfrReactor.RunState.SELF_DESTRUCT, false, 3320, "terf:powerpurge", "ambient", 10.0F, 2.0F));

    private StfrSelfDestructTimeline() {
    }
}
