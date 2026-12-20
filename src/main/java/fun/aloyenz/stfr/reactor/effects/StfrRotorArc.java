package fun.aloyenz.stfr.reactor.effects;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.failure.StfrFailureEffects;

/** Server and renderer trace the same discharge beyond the rotor hub. */
public final class StfrRotorArc {

    private StfrRotorArc() {
    }

    public static Vec3d end(World world, Vec3d rotor, EnumFacing side) {
        Vec3d direction = new Vec3d(side.getDirectionVec());
        Vec3d far = rotor.add(direction.scale(20));
        RayTraceResult hit = world.rayTraceBlocks(rotor.add(direction.scale(1.5)), far, false, true, false);
        return hit == null ? far : hit.hitVec;
    }

    public static void tick(StfrReactor reactor, World world, int seed, int tick) {
        int mask = arcMask(seed, tick);
        if (mask == 0)
            return;
        int age = tick - (tick >= RELAPSE - 30 ? RELAPSE : ARC);
        Vec3d center = new Vec3d(reactor.center).add(.5, .5, .5);
        Set<EntityPlayer> hit = new HashSet<>();
        for (EnumFacing side : EnumFacing.VALUES) {
            if ((mask & 1 << side.ordinal()) == 0)
                continue;
            Vec3d hub = new Vec3d(reactor.center.offset(side, 9)).add(.5, .5, .5);
            StfrEmergencyEffects.particle(world, hub, EnumParticleTypes.FIREWORKS_SPARK, age < 0 ? 3 : 10, 1, .15);
            if (age < 0)
                continue;
            Vec3d end = end(world, hub, side);
            StfrEmergencyEffects.particle(world, end, EnumParticleTypes.FIREWORKS_SPARK, 12, .4, .3);
            if (age % 5 != 0 || !reactor.failure().allowsPhysical(world, StfrFailureEffects.PLAYER_DAMAGE))
                continue;
            AxisAlignedBB path = new AxisAlignedBB(center.x, center.y, center.z, end.x, end.y, end.z).grow(2);
            for (EntityPlayer player : world.getEntitiesWithinAABB(EntityPlayer.class, path)) {
                if (player.isSpectator() || player.capabilities.isCreativeMode || !hit.add(player))
                    continue;
                // Vanilla's damage cooldown exceeds the five-tick discharge interval.
                int previous = player.hurtResistantTime;
                player.hurtResistantTime = 0;
                player.attackEntityFrom(DamageSource.LIGHTNING_BOLT, 10F);
                player.hurtResistantTime = Math.max(previous, player.hurtResistantTime);
            }
        }
    }
}
