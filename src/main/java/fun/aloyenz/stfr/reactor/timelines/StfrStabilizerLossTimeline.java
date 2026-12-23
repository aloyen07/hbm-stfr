package fun.aloyenz.stfr.reactor.timelines;

import java.util.List;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.Event;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline.TimedSound;

final class StfrStabilizerLossTimeline {

    static final List<Event> EVENTS = List.of(new Event(StfrReactor.RunState.STABILIZER_LOSS, false, 300, "", 1),
            new Event(StfrReactor.RunState.STABILIZER_LOSS, false, 301, "", 0),
            new Event(StfrReactor.RunState.STABILIZER_LOSS, false, 1636, "stfr.stab_loss.fail_in_2m", 2),
            new Event(StfrReactor.RunState.STABILIZER_LOSS, false, 2785, "stfr.stab_loss.fail_in_1m", 2),
            new Event(StfrReactor.RunState.STABILIZER_LOSS, false, 3340, "stfr.stab_loss.fail_in_30s", 2));
    static final List<TimedSound> SOUNDS = List.of(
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F),
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F),
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F),
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F),
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F),
            new TimedSound(StfrReactor.RunState.STABILIZER_LOSS, false, 3960, "terf:dem.metal_2", "master", 10.0F,
                    0.8F));

    private StfrStabilizerLossTimeline() {
    }
}
