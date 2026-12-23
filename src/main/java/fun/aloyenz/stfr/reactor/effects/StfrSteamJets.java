package fun.aloyenz.stfr.reactor.effects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import com.hbm.blocks.generic.BlockNTMGlass;
import com.hbm.blocks.generic.BlockNTMGlassPane;
import com.hbm.handler.ArmorUtil;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.failure.StfrFailureEffects;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;

/** Both sides reconstruct the same expanding fronts from the scene clock. */
public final class StfrSteamJets {

    public static final int LIFE = 25;
    private static final DamageSource STEAM = new DamageSource("hotFloor").setDamageBypassesArmor();
    private final List<Jet> active = new ArrayList<>();
    private final Map<UUID, Integer> nextHit = new HashMap<>();

    public static int count(int tick) {
        int elapsed = tick - StfrCoreVaporizingState.STEAM;
        if (elapsed < 0 || tick >= StfrCoreVaporizingState.SHIELD_END)
            return 0;
        boolean surge = elapsed % 86 < 10;
        if (tick >= StfrCoreVaporizingState.PURGE)
            return surge ? 24 : 12;
        return surge ? 48 : 24;
    }

    public static Vec3d direction(int tick, int index) {
        double offset = (tick * .61803398875) % 1;
        double y = 2 * (index + offset) / count(tick) - 1;
        double radial = Math.sqrt(1 - y * y);
        double angle = index * 2.39996323 + tick * .731;
        return new Vec3d(radial * Math.cos(angle), y, radial * Math.sin(angle));
    }

    /** Sample uniformly in solid angle within 15 degrees of the outlet normal. */
    public static Vec3d ventDirection(Vec3d outward, Vec3d axial, Vec3d tangent, Random random) {
        double cosine = 1 - random.nextDouble() * (1 - Math.cos(Math.toRadians(15)));
        double radial = Math.sqrt(1 - cosine * cosine);
        double angle = random.nextDouble() * 2 * Math.PI;
        return outward.scale(cosine).add(axial.scale(radial * Math.cos(angle)))
                .add(tangent.scale(radial * Math.sin(angle)));
    }

    public static double distance(int age) {
        return age * (3 - age / (double) LIFE);
    }

    public static float damage(int age, boolean protectedSuit) {
        return (8F - 4F * age / (LIFE - 1)) * (protectedSuit ? .15F : 1F);
    }

    public static boolean glass(IBlockState state) {
        return state.getMaterial() == Material.GLASS || state.getBlock() instanceof BlockNTMGlass
                || state.getBlock() instanceof BlockNTMGlassPane;
    }

    private static final class Jet {

        final Vec3d direction;
        int age;
        Jet(Vec3d direction) {
            this.direction = direction;
        }
    }

    public void tick(StfrReactor reactor, World world, int tick) {
        if (tick == StfrCoreVaporizingState.STEAM) {
            active.clear();
            nextHit.clear();
        }
        boolean breakGlass = reactor.failure().allowsPhysical(world, StfrFailureEffects.STRUCTURE);
        boolean hurt = reactor.failure().allowsPhysical(world, StfrFailureEffects.PLAYER_DAMAGE);
        Vec3d origin = new Vec3d(reactor.center).add(.5, .5, .5);
        for (int i = 0; i < count(tick); i++)
            active.add(new Jet(direction(tick, i)));
        List<EntityPlayer> nearby = new ArrayList<>();
        if (hurt)
            for (EntityPlayer player : world.playerEntities)
                if (!player.isSpectator() && !player.capabilities.isCreativeMode
                        && player.getDistanceSq(reactor.center) < 52 * 52)
                    nearby.add(player);
        active.removeIf(jet -> {
            Vec3d start = origin.add(jet.direction.scale(distance(jet.age)));
            Vec3d end = origin.add(jet.direction.scale(distance(jet.age + 1)));
            if (!world.isBlockLoaded(new BlockPos(end)))
                return true;
            RayTraceResult hit;
            while ((hit = world.rayTraceBlocks(start, end, false, true, false)) != null) {
                BlockPos pos = hit.getBlockPos();
                IBlockState state = world.getBlockState(pos);
                if (!breakGlass || !glass(state) || state.getBlockHardness(world, pos) < 0
                        || !world.destroyBlock(pos, false)) {
                    end = hit.hitVec;
                    break;
                }
            }
            for (EntityPlayer player : nearby) {
                if (tick < nextHit.getOrDefault(player.getUniqueID(), 0))
                    continue;
                AxisAlignedBB box = player.getEntityBoundingBox();
                if (!box.contains(start) && box.calculateIntercept(start, end) == null)
                    continue;
                if (player.attackEntityFrom(STEAM, damage(jet.age, ArmorUtil.checkForHazmatOnly(player)))) {
                    nextHit.put(player.getUniqueID(), tick + 10);
                    if (!reactor.failure().allowsPhysical(world, StfrFailureEffects.SHOCKWAVE))
                        continue;
                    Vec3d push = jet.direction.scale(.65 - .015 * jet.age);
                    player.addVelocity(push.x, push.y + .12, push.z);
                    player.velocityChanged = true;
                }
            }
            return hit != null || ++jet.age >= LIFE;
        });
    }
}
