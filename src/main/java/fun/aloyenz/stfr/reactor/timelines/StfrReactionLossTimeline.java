package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrReactionLossTimeline {

    static final List<Event> EVENTS = List.of(
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 2105, "stfr.reaction_loss.instability", 4),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 20, "stfr.reaction_loss.stabilizer_fail", 3),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 450, "stfr.reaction_loss.restab_options", 1),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 451, "", 0),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 452, "", 0),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 453, "", 0),
            new Event(StfrReactor.RunState.REACTION_LOSS, false, 454, "", 0));
    static final List<TimedSound> SOUNDS = List.of();

    private StfrReactionLossTimeline() {
    }
}
