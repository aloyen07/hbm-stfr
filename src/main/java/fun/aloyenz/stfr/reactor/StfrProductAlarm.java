package fun.aloyenz.stfr.reactor;

import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.simulation.ProductInventory;
import fun.aloyenz.stfr.sound.StfrSceneSounds;

/** Independent cadence on the ordinary alarm network, with no extra notification beep. */
final class StfrProductAlarm {

    private int phase;
    private int level;

    static int level(int amount) {
        return ProductInventory.alarmLevel(amount);
    }

    boolean advance(int amount) {
        level = level(amount);
        if (level == 0) {
            phase = 0;
            return false;
        }
        boolean play = phase == 0 || phase == 5 || phase == 10;
        phase = (phase + 1) % 30;
        return play;
    }

    void tick(StfrReactor r, World world) {
        int previous = level;
        boolean play = advance(r.resources.products().amount());
        if (level > previous) {
            boolean full = level == 2;
            StfrAnnouncementController.announce(r, world, full ? "warn.products_full" : "warn.products_high",
                    full ? StfrReactor.Severity.CRITICAL : StfrReactor.Severity.WARNING, null, false);
        }
        if (play)
            StfrAnnouncementController.playAlarm(r, world, StfrSceneSounds.get("alarms.amogus"), SoundCategory.AMBIENT,
                    4F, 1F);
    }
}
