package fun.aloyenz.stfr.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRedstone;
import net.minecraft.entity.Entity;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import fun.aloyenz.stfr.StfrClientEffectsConfig;
import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.api.client.StfrCoreLight;
import fun.aloyenz.stfr.client.render.core.RenderReactorCore;
import fun.aloyenz.stfr.client.render.core.StfrCoreFlashes;
import fun.aloyenz.stfr.client.render.core.StfrFakeCoreVisuals;
import fun.aloyenz.stfr.client.render.effect.RenderStfrEmergencyEffects;
import fun.aloyenz.stfr.client.render.effect.StfrDisassemblyVisuals;
import fun.aloyenz.stfr.client.render.effect.StfrEmergencyLight;
import fun.aloyenz.stfr.client.render.effect.StfrMagneticVisuals;
import fun.aloyenz.stfr.client.render.effect.StfrSelfDestructRays;
import fun.aloyenz.stfr.client.render.effect.StfrVolumetricLight;
import fun.aloyenz.stfr.client.render.particle.StfrSteamParticle;
import fun.aloyenz.stfr.client.render.tile.RenderLightningRods;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.effects.StfrChamberLight;
import fun.aloyenz.stfr.reactor.physics.StfrMagneticCollapse;
import fun.aloyenz.stfr.reactor.physics.StfrRotorRunout;
import fun.aloyenz.stfr.reactor.physics.StfrSelfDestructLight;
import fun.aloyenz.stfr.reactor.physics.StfrSelfDestructPalette;
import fun.aloyenz.stfr.reactor.physics.StfrStartupFailureLight;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;
import fun.aloyenz.stfr.structure.StfrElectrodes;

/** Client render state keyed by reactor center, independent of any controller tile. */
@Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)
public final class StfrClientVisuals {

    private static final Map<Long, Snapshot> STATES = new HashMap<>();
    private static World currentWorld;
    private static final Map<Long, CoreRemnant> REMNANTS = new HashMap<>();

    /** One server event per reacting tick. Never create a world explosion. */
    public static void annihilation(Minecraft mc, BlockPos center, int count) {
        double x = center.getX() + .5, y = center.getY() + .5, z = center.getZ() + .5;
        if (mc.player == null || mc.player.getDistanceSq(x, y, z) > 64 * 64)
            return;
        var random = ThreadLocalRandom.current();
        mc.world.playSound(x, y, z, SoundEvents.BLOCK_NOTE_SNARE, SoundCategory.AMBIENT, 4F, 2F, false);
        Snapshot snapshot = currentWorld == mc.world ? STATES.get(center.toLong()) : null;
        double radius = snapshot != null && snapshot.plasmaRadius > 0
                ? snapshot.plasmaRadius
                : RenderReactorCore.plasmaRadius(1, mc.world.getTotalWorldTime());
        for (int i = 0; i < count; i++) {
            // Uniform volume sampling. Large TNT sprites extend outside the opaque plasma.
            double r = radius * Math.cbrt(random.nextDouble());
            double vertical = random.nextDouble(-1, 1), angle = random.nextDouble(2 * Math.PI);
            double ring = r * Math.sqrt(1 - vertical * vertical);
            mc.effectRenderer.spawnEffectParticle(EnumParticleTypes.EXPLOSION_LARGE.getParticleID(),
                    x + ring * Math.cos(angle), y + r * vertical, z + ring * Math.sin(angle), 0, 0, 0);
        }
    }

    private static final class CoreRemnant extends ParticleRedstone {

        CoreRemnant(World world, BlockPos center, int life) {
            super(world, center.getX() + .5, center.getY() + .5, center.getZ() + .5, .35F, 1F, 0F, 0F);
            motionX = motionY = motionZ = 0;
            setMaxAge(Math.max(1, life));
        }
    }

    @SubscribeEvent
    public static void remnantTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        World world = Minecraft.getMinecraft().world;
        REMNANTS.entrySet().removeIf(entry -> {
            Snapshot snapshot = STATES.get(entry.getKey());
            double recovery = snapshot == null || world == null
                    ? 0
                    : snapshot.recoveryTicks + Math.max(0, world.getTotalWorldTime() - snapshot.time);
            boolean active = world != null && currentWorld == world && snapshot != null
                    && snapshot.runState == StfrReactor.RunState.SHUTDOWN_FAILURE.getId() && recovery >= 990
                    && recovery < 1400 && world.getTotalWorldTime() - snapshot.time <= 80;
            if (!active)
                entry.getValue().setExpired();
            return !active;
        });
        if (world == null || currentWorld != world)
            return;
        for (Map.Entry<Long, Snapshot> entry : STATES.entrySet()) {
            Snapshot snapshot = entry.getValue();
            double recovery = snapshot.recoveryTicks + Math.max(0, world.getTotalWorldTime() - snapshot.time);
            if (snapshot.runState != StfrReactor.RunState.SHUTDOWN_FAILURE.getId() || recovery < 990 || recovery >= 1400
                    || world.getTotalWorldTime() - snapshot.time > 80 || REMNANTS.containsKey(entry.getKey()))
                continue;
            CoreRemnant particle = new CoreRemnant(world, BlockPos.fromLong(entry.getKey()),
                    (int) Math.ceil(1400 - recovery));
            REMNANTS.put(entry.getKey(), particle);
            Minecraft.getMinecraft().effectRenderer.addEffect(particle);
        }
    }

    @SubscribeEvent
    public static void disassemblyTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getMinecraft().isGamePaused())
            return;
        World world = Minecraft.getMinecraft().world;
        StfrDisassemblyVisuals.tick(world);
        if (world == null || currentWorld != world)
            return;
        for (Map.Entry<Long, Snapshot> entry : STATES.entrySet()) {
            Snapshot state = entry.getValue();
            if (world.getTotalWorldTime() - state.time > 80)
                continue;
            double elapsed = world.getTotalWorldTime() - state.time;
            if (state.runState == StfrReactor.RunState.CORE_VAPORIZING.getId()) {
                StfrSteamParticle.emit(world, BlockPos.fromLong(entry.getKey()), (int) (state.ticks + elapsed));
            }
            if (state.runState == StfrReactor.RunState.TURBINE_OVERHEAT.getId()) {
                int tick = (int) (state.ticks + elapsed);
                BlockPos center = BlockPos.fromLong(entry.getKey());
                StfrOverheatCue.play(world, center, state.lastCueTick, tick);
                state.lastCueTick = Math.max(state.lastCueTick, tick);
                if (tick >= StfrTurbineOverheat.VENT && tick < StfrTurbineOverheat.VENT_END)
                    StfrSteamParticle.vent(world, center, tick - StfrTurbineOverheat.VENT);
            }
            boolean shutdown = state.runState == StfrReactor.RunState.SHUTDOWN_FAILURE.getId()
                    && state.recoveryTicks == 0 && state.ticks + elapsed >= 4950 && state.ticks + elapsed < 5300;
            if (state.runState == StfrReactor.RunState.SELF_DESTRUCT.getId() && state.ticks + elapsed >= 3320)
                StfrDisassemblyVisuals.emitTracks(world, BlockPos.fromLong(entry.getKey()));
            if (state.runState == StfrReactor.RunState.MELTDOWN.getId() || shutdown)
                StfrDisassemblyVisuals.emit(world, BlockPos.fromLong(entry.getKey()),
                        shutdown && state.ticks + elapsed >= 5150);
        }
    }

    public static void shake(BlockPos pos, int ticks, int frequency, int magnitude) {
        shake(pos, ticks, frequency, magnitude, false);
    }

    public static void shake(BlockPos pos, int ticks, int frequency, int magnitude, boolean sustained) {
        StfrCameraShake.shake(pos, ticks, frequency, magnitude, sustained);
    }

    public static void fadeShake(BlockPos pos, int ticks) {
        StfrCameraShake.fadeShake(pos, ticks);
    }

    @SubscribeEvent
    public static void camera(EntityViewRenderEvent.CameraSetup event) {
        StfrCameraShake.camera(event, currentWorld, STATES);
    }

    public static double magneticTick(BlockPos center, float partial) {
        World world = Minecraft.getMinecraft().world;
        Snapshot snapshot = STATES.get(center.toLong());
        return world == null || world != currentWorld || snapshot == null
                || snapshot.runState != StfrReactor.RunState.UNDERLOAD.getId()
                || world.getTotalWorldTime() - snapshot.time > 80
                        ? -1
                        : snapshot.ticks + world.getTotalWorldTime() - snapshot.time + partial;
    }

    private StfrClientVisuals() {
    }

    public static void update(World world, BlockPos center, double angle, int velocity, int runState, int ticks,
            int recoveryTicks, boolean unstable, boolean coreExists, int electrodeMask, boolean digamma,
            int destabilizerStage, int destabilizerTicks, float selfCharge, float coreOpacity, int arcSeed) {
        if (currentWorld != world) {
            STATES.clear();
            currentWorld = world;
        }
        Snapshot previous = STATES.get(center.toLong());
        float previousOpacity = previous == null ? coreOpacity : previous.opacity(world.getTotalWorldTime());
        Snapshot next = new Snapshot(angle, velocity, runState, ticks, recoveryTicks, unstable, coreExists,
                electrodeMask, digamma, destabilizerStage, destabilizerTicks, selfCharge, coreOpacity, previousOpacity,
                world.getTotalWorldTime());
        next.arcSeed = arcSeed;
        if (previous != null && previous.runState == runState && previous.arcSeed == arcSeed)
            next.lastCueTick = previous.lastCueTick;
        if (previous != null)
            next.plasmaRadius = previous.plasmaRadius;
        STATES.put(center.toLong(), next);
    }

    static int overheatTick(World world, BlockPos center) {
        if (!turbineOverheating(world, center))
            return -1;
        Snapshot state = STATES.get(center.toLong());
        return state.ticks + (int) (world.getTotalWorldTime() - state.time);
    }

    public static boolean turbineOverheating(World world, BlockPos center) {
        Snapshot snapshot = currentWorld == world ? STATES.get(center.toLong()) : null;
        return snapshot != null && snapshot.runState == StfrReactor.RunState.TURBINE_OVERHEAT.getId();
    }

    public static double rotorAngle(World world, BlockPos center, float partialTicks, EnumFacing side) {
        double angle = angle(world, center, partialTicks);
        Snapshot snapshot = currentWorld == world ? STATES.get(center.toLong()) : null;
        if (snapshot == null || snapshot.runState != StfrReactor.RunState.TURBINE_OVERHEAT.getId())
            return angle;
        double tick = snapshot.ticks + Math.max(0, world.getTotalWorldTime() - snapshot.time) + partialTicks;
        return angle + StfrTurbineOverheat.restartAngle(center.toLong(), side.ordinal(), tick);
    }

    public static double angle(World world, BlockPos center, float partialTicks) {
        if (currentWorld != world)
            return 0;
        Snapshot snapshot = STATES.get(center.toLong());
        if (snapshot == null)
            return 0;
        double elapsed = Math.max(0, world.getTotalWorldTime() - snapshot.time) + partialTicks;
        if (snapshot.runState == StfrReactor.RunState.SHUTDOWN_FAILURE.getId() && snapshot.recoveryTicks >= 990) {
            double remaining = Math.max(1, 1400 - snapshot.recoveryTicks);
            elapsed = Math.min(elapsed, remaining);
            return snapshot.angle + snapshot.velocity * .001D * (elapsed - elapsed * elapsed / (2 * remaining));
        }
        return snapshot.angle + elapsed * snapshot.velocity * .001D;
    }

    public static StfrRotorRunout.Sample rotorRunout(World world, BlockPos center, float partialTicks,
            EnumFacing axis) {
        Snapshot s = currentWorld == world ? STATES.get(center.toLong()) : null;
        if (s == null || s.runState != StfrReactor.RunState.SHUTDOWN_FAILURE.getId() || s.coreExists
                || s.recoveryTicks < 990 || s.recoveryTicks >= 1400)
            return StfrRotorRunout.sample(0, 0, 0, 0);
        double t = s.recoveryTicks + Math.max(0, world.getTotalWorldTime() - s.time) + partialTicks;
        double speed = s.recoveryTicks >= 990
                ? s.velocity * Math.max(0, 1400 - t) / Math.max(1, 1400 - s.recoveryTicks)
                : s.velocity;
        return StfrRotorRunout.sample(t, angle(world, center, partialTicks), speed, axis.ordinal());
    }

    /** Current client data, independent of whether built-in rendering is enabled. */
    public static List<StfrCoreLight> coreLights(float partial) {
        List<StfrCoreLight> result = new ArrayList<>(StfrFakeCoreVisuals.lights(partial));
        result.addAll(StfrCoreFlashes.lights(partial));
        World world = Minecraft.getMinecraft().world;
        if (world == null || currentWorld != world)
            return result;
        for (Map.Entry<Long, Snapshot> entry : STATES.entrySet()) {
            Snapshot s = entry.getValue();
            if (world.getTotalWorldTime() - s.time > 80)
                continue;
            if (s.runState == StfrReactor.RunState.REACTION_LOSS.getId()
                    || s.runState == StfrReactor.RunState.UNDERLOAD.getId()) {
                double t = s.ticks + world.getTotalWorldTime() - s.time + partial;
                StfrReactor.RunState mode = StfrReactor.RunState.fromId(s.runState);
                result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()), mode, t,
                        (float) StfrMagneticCollapse.light(mode, t) * StfrClientEffectsConfig.intensity,
                        StfrClientEffectsConfig.radius, false, StfrMagneticCollapse.exposurePulse(mode, t),
                        mode == StfrReactor.RunState.UNDERLOAD ? 1F : .25F,
                        mode == StfrReactor.RunState.UNDERLOAD ? 1F : .85F, 1F));
                continue;
            }
            if (s.runState == StfrReactor.RunState.STARTUP_FAILURE.getId()) {
                double t = s.ticks + world.getTotalWorldTime() - s.time + partial;
                float power = StfrStartupFailureLight.surface(t, s.recoveryTicks);
                if (power > 0)
                    result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()),
                            StfrReactor.RunState.STARTUP_FAILURE, t, power * StfrClientEffectsConfig.intensity,
                            StfrClientEffectsConfig.radius, false, false, .57F, .09F, 1F));
                continue;
            }
            if (s.runState == StfrReactor.RunState.CORE_VAPORIZING.getId()) {
                double t = s.ticks + world.getTotalWorldTime() - s.time + partial;
                float power = (float) StfrCoreVaporizingState.light(t);
                if (power > 0)
                    result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()),
                            StfrReactor.RunState.CORE_VAPORIZING, t, power * StfrClientEffectsConfig.intensity,
                            StfrClientEffectsConfig.radius, false, false, 1F, .025F, .012F));
                continue;
            }
            if (!s.coreExists)
                continue;
            if (s.runState == StfrReactor.RunState.TURBINE_OVERHEAT.getId()) {
                double tick = s.ticks + world.getTotalWorldTime() - s.time + partial;
                float red = (float) StfrTurbineOverheat.progress(tick, StfrTurbineOverheat.RED_LIGHT,
                        StfrTurbineOverheat.TEN_BLOCKS);
                if (tick >= StfrTurbineOverheat.RED_LIGHT)
                    result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()),
                            StfrReactor.RunState.TURBINE_OVERHEAT, tick, (1F + red) * StfrClientEffectsConfig.intensity,
                            StfrClientEffectsConfig.radius, false, false, 1F, .13F - .12F * red, .07F - .065F * red));
                continue;
            }
            if (s.runState == StfrReactor.RunState.SELF_DESTRUCT.getId()) {
                double t = s.ticks + world.getTotalWorldTime() - s.time + partial;
                float power = StfrSelfDestructLight.intensity(t, s.selfCharge, s.coreExists);
                StfrSelfDestructPalette.Color color = StfrSelfDestructPalette.color(t, s.selfCharge);
                if (power > 0)
                    result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()),
                            StfrReactor.RunState.SELF_DESTRUCT, t, power * StfrClientEffectsConfig.intensity,
                            StfrClientEffectsConfig.radius, false, false, color.red, color.green, color.blue));
                continue;
            }
            if (s.runState != StfrReactor.RunState.MELTDOWN.getId()
                    && s.runState != StfrReactor.RunState.DETONATION.getId())
                continue;
            result.add(new StfrCoreLight(world.provider.getDimension(), BlockPos.fromLong(entry.getKey()),
                    StfrReactor.RunState.fromId(s.runState), s.ticks + world.getTotalWorldTime() - s.time + partial,
                    StfrClientEffectsConfig.intensity, StfrClientEffectsConfig.radius));
        }
        return result;
    }

    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        try (StfrEmissiveState emission = new StfrEmissiveState()) {
            Minecraft mc = Minecraft.getMinecraft();
            World world = mc.world;
            Entity camera = mc.getRenderViewEntity();
            if (world == null || camera == null)
                return;
            if (currentWorld != world) {
                STATES.clear();
                currentWorld = world;
                return;
            }
            float partial = event.getPartialTicks();
            double cx = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
            double cy = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
            double cz = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
            STATES.entrySet().removeIf(entry -> world.getTotalWorldTime() - entry.getValue().time > 80);
            for (Map.Entry<Long, Snapshot> entry : STATES.entrySet()) {
                BlockPos center = BlockPos.fromLong(entry.getKey());
                if (center.distanceSq(cx, cy, cz) > 192D * 192D)
                    continue;
                Snapshot state = entry.getValue();
                boolean failure = state.runState == StfrReactor.RunState.STARTUP_FAILURE.getId();
                boolean meltdown = state.runState == StfrReactor.RunState.MELTDOWN.getId();
                boolean emergency = failure || meltdown;
                if (state.runState == StfrReactor.RunState.SELF_DESTRUCT.getId() && state.coreExists
                        && state.ticks >= 3320) {
                    StfrEmergencyLight.renderSelfDestruct(world, center, cx, cy, cz,
                            world.getTotalWorldTime() + partial);
                    StfrSelfDestructRays.render(world, center, cx, cy, cz,
                            state.ticks + Math.max(0, world.getTotalWorldTime() - state.time) + partial);
                }
                if (failure)
                    StfrEmergencyLight.startupFailure(world, center, cx, cy, cz, world.getTotalWorldTime() + partial,
                            state.ticks + Math.max(0, world.getTotalWorldTime() - state.time) + partial,
                            state.recoveryTicks);
                else if (emergency)
                    StfrEmergencyLight.render(world, center, cx, cy, cz, world.getTotalWorldTime() + partial, meltdown);
                double elapsed = Math.max(0, world.getTotalWorldTime() - state.time) + partial;
                if (state.runState == StfrReactor.RunState.REACTION_LOSS.getId()
                        || state.runState == StfrReactor.RunState.UNDERLOAD.getId())
                    StfrMagneticVisuals.render(world, center, cx, cy, cz, StfrReactor.RunState.fromId(state.runState),
                            state.ticks + elapsed);
                // Keep vanilla terrain occlusion; never turn chamber glass into an opaque depth wall.
                StfrReactor.RunState mode = StfrReactor.RunState.fromId(state.runState);
                if (!emergency && mode != null && !mode.emergency())
                    StfrVolumetricLight.stable(
                            world, center, cx, cy, cz, world.getTotalWorldTime() + partial, StfrChamberLight
                                    .formation(StfrReactor.RunState.fromId(state.runState), state.ticks + elapsed),
                            state.destabilizerStage, state.destabilizerTicks + elapsed);
                if (mode != null && mode.emergency()) {
                    if (mode != StfrReactor.RunState.SELF_DESTRUCT || state.coreExists)
                        StfrVolumetricLight.contingency(world, center, cx, cy, cz, world.getTotalWorldTime() + partial,
                                mode,
                                mode == StfrReactor.RunState.CORE_VAPORIZING ? state.ticks + elapsed : state.ticks,
                                state.recoveryTicks);
                }
                if (mode != null)
                    RenderStfrEmergencyEffects.render(world, center, cx, cy, cz,
                            StfrReactor.RunState.fromId(state.runState),
                            state.runState == StfrReactor.RunState.TURBINE_OVERHEAT.getId()
                                    ? state.ticks + (int) elapsed
                                    : state.ticks,
                            state.recoveryTicks > 0 ? state.recoveryTicks + elapsed : 0, state.destabilizerStage,
                            state.destabilizerTicks + elapsed, angle(world, center, partial), state.arcSeed);
                List<StfrElectrodes.Chain> electrodes = new ArrayList<>();
                for (StfrElectrodes.Chain chain : StfrElectrodes.chains())
                    if ((state.electrodeMask & 1 << (chain.direction.ordinal() * 5 + chain.index + 1)) != 0
                            && chain.works(world, center))
                        electrodes.add(chain);
                state.plasmaRadius = RenderReactorCore.render(center.getX() - cx + .5D, center.getY() - cy + .5D,
                        center.getZ() - cz + .5D, state.runState,
                        state.recoveryTicks > 0 && state.runState == StfrReactor.RunState.STABILIZER_LOSS.getId()
                                ? Math.max(0, state.ticks - 10 * elapsed)
                                : state.ticks + (state.recoveryTicks > 0 ? 0 : elapsed),
                        world.getTotalWorldTime() + partial,
                        state.recoveryTicks > 0 ? state.recoveryTicks + elapsed : 0, electrodes, state.coreExists,
                        state.digamma, state.destabilizerStage, state.selfCharge,
                        state.opacity(world.getTotalWorldTime() + partial));
                RenderLightningRods.render(world, center, state.runState,
                        state.ticks + Math.max(0, world.getTotalWorldTime() - state.time) + partial,
                        world.getTotalWorldTime() + partial, cx, cy, cz);
            }

        }
    }

    static final class Snapshot {

        double plasmaRadius;
        final double angle;
        int arcSeed;
        int lastCueTick = -1;
        final int velocity, runState, ticks, recoveryTicks;
        final boolean unstable;
        final boolean coreExists, digamma;
        final int destabilizerStage, destabilizerTicks;
        final int electrodeMask;
        final long time;
        final float selfCharge, coreOpacity, previousOpacity;

        float opacity(double now) {
            if (coreOpacity < 0 || previousOpacity < 0)
                return coreOpacity;
            float t = (float) Math.max(0, Math.min(1, (now - time) / 2D));
            t = t * t * (3 - 2 * t);
            return previousOpacity + (coreOpacity - previousOpacity) * t;
        }

        Snapshot(double angle, int velocity, int runState, int ticks, int recoveryTicks, boolean unstable,
                boolean coreExists, int electrodeMask, boolean digamma, int destabilizerStage, int destabilizerTicks,
                float selfCharge, float coreOpacity, float previousOpacity, long time) {
            this.angle = angle;
            this.velocity = velocity;
            this.runState = runState;
            this.ticks = ticks;
            this.time = time;
            this.recoveryTicks = recoveryTicks;
            this.unstable = unstable;
            this.coreExists = coreExists;
            this.electrodeMask = electrodeMask;
            this.digamma = digamma;
            this.destabilizerStage = destabilizerStage;
            this.destabilizerTicks = destabilizerTicks;
            this.selfCharge = selfCharge;
            this.coreOpacity = coreOpacity;
            this.previousOpacity = previousOpacity;
        }
    }
}
