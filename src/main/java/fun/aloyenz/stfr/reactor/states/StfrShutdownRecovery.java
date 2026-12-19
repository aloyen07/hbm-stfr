package fun.aloyenz.stfr.reactor.states;

import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.*;

import java.util.List;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.failure.StfrFailureEffects;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;

final class StfrShutdownRecovery {

    private StfrShutdownRecovery() {
    }

    static void tick(StfrEmergencyController controller, World w) {
        StfrReactor r = controller.r;
        int recovery = controller.recovery;
        if (recovery == 395)
            controller.surge(w);
        if (recovery == 400)
            r.failure().shake(w, 256, 1000, 100, 20, true);
        if (recovery >= 400 && recovery <= 675)
            controller.rotorParticles(w, EnumParticleTypes.CLOUD, 10);
        if (recovery >= 675 && recovery <= 990)
            controller.rotorParticles(w, EnumParticleTypes.FLAME, 10);
        if (recovery >= 695 && recovery <= 970)
            for (EnumFacing side : EnumFacing.VALUES)
                controller.particles(w, r.center.offset(side, 10), EnumParticleTypes.FLAME, 20, .5, .5);
        if (recovery >= 695 && recovery <= 990) {
            r.core().purge(.04);
            controller.particles(w, r.center, EnumParticleTypes.FIREWORKS_SPARK, 20, 1, .2);
        }
        if (recovery >= 990)
            controller.rotorParticles(w, EnumParticleTypes.SMOKE_LARGE, 10);
        int[] times = {800, 855, 870, 920, 940, 950};
        for (int i = 0; i < times.length; i++)
            if (recovery == times[i]) {
                controller.rotorExplosion(w, EnumFacing.VALUES[i]);
                r.removeRecoveryShielding(w, EnumFacing.VALUES[i]);
                List<TileEntityFuelSlot> slots = controller.fuelSlots(w);
                EnumFacing explodedSide = EnumFacing.VALUES[i];
                slots.removeIf(slot -> r.fuelSlotDirection(slot.getPos()) != explodedSide);
                if (!slots.isEmpty()) {
                    TileEntityFuelSlot slot = slots.get(0);
                    r.failure().blastDamage(w, slot.getPos(), 1.5F);
                    controller.particles(w, slot.getPos(), EnumParticleTypes.CLOUD, 1000, 0, 1);
                    controller.particles(w, slot.getPos(), EnumParticleTypes.EXPLOSION_HUGE, 1, 0, 0);
                    controller.sound(w, "explosion.bang2", SoundCategory.MASTER, 10, 1);
                    controller.sound(w, "explosion.bang2", SoundCategory.MASTER, 10, .5F);
                    r.failure().shake(w, 80, 20, 100, 20);
                    if (r.failure().allowsPhysical(w, StfrFailureEffects.STRUCTURE)) {
                        slot.removeForBreak();
                        w.destroyBlock(slot.getPos(), false);
                    }
                }
            }
        if (recovery == 695)
            r.failure().shake(w, 256, 705, 300, 20, true);
        if (recovery == 1400)
            r.emergencyTick(r.stateTicks(), 0);
        if (recovery == 990) {
            r.failure().fadeShake(w, 256, 410);
            r.removeRecoveryShielding(w, null);
            r.failure().crashMainframes(w, 1300);
            r.core().deactivate();
            controller.burst(w);
            controller.broadcast(w, "stfr.shut_fail.restab_end",
                    "Shutdown Failure Restabilization Sequence Successful. Reactor Core Is Now" + " Offline.", 1);
        }
        if (recovery >= 1500) {
            r.emergencyEnter(w, OFFLINE);
            r.requestUnlock();
        }
    }
}
