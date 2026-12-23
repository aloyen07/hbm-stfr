package fun.aloyenz.stfr.client.render;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;

import fun.aloyenz.stfr.client.render.StfrClientVisuals.Snapshot;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.physics.StfrRotorVibration;
import fun.aloyenz.stfr.reactor.physics.StfrShakeMixer;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;

final class StfrCameraShake {

    private StfrCameraShake() {
    }

    private static final Map<Long, StfrShakeMixer> SHAKES = new HashMap<>();
    private static World shakeWorld;

    static void shake(BlockPos pos, int ticks, int frequency, int magnitude, boolean sustained) {
        World world = Minecraft.getMinecraft().world;
        if (world == null)
            return;
        if (shakeWorld != world) {
            SHAKES.clear();
            shakeWorld = world;
        }
        SHAKES.computeIfAbsent(pos.toLong(), key -> new StfrShakeMixer()).add(world.getTotalWorldTime(), ticks,
                frequency, magnitude, sustained);
    }

    static void fadeShake(BlockPos pos, int ticks) {
        World world = Minecraft.getMinecraft().world;
        StfrShakeMixer mixer = SHAKES.get(pos.toLong());
        if (world != null && world == shakeWorld && mixer != null)
            mixer.fadeBackground(world.getTotalWorldTime(), ticks);
    }

    private static double shakeGain(World world, long center, World visualWorld, Map<Long, Snapshot> states) {
        Snapshot state = visualWorld == world ? states.get(center) : null;
        return state != null && state.runState == StfrReactor.RunState.SHUTDOWN_FAILURE.getId()
                && state.recoveryTicks > 0 ? .5 : 1;
    }

    static void camera(EntityViewRenderEvent.CameraSetup event, World visualWorld, Map<Long, Snapshot> states) {
        World world = Minecraft.getMinecraft().world;
        if (world == null) {
            SHAKES.clear();
            return;
        }
        if (shakeWorld != world) {
            SHAKES.clear();
            shakeWorld = world;
        }
        SHAKES.values().removeIf(mixer -> mixer.prune(world.getTotalWorldTime()));
        double pitch = 0, yaw = 0, roll = 0, impact = 0;
        for (Map.Entry<Long, StfrShakeMixer> entry : SHAKES.entrySet()) {
            StfrShakeMixer.Sample sample = entry.getValue().sample(
                    world.getTotalWorldTime() + event.getRenderPartialTicks(),
                    shakeGain(world, entry.getKey(), visualWorld, states));
            pitch += sample.pitch;
            yaw += sample.yaw;
            roll += sample.roll;
            impact = Math.max(impact, sample.impact);
        }
        Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
        if (visualWorld == world && camera != null) {
            double weight = StfrRotorVibration.backgroundWeight(impact);
            for (Map.Entry<Long, Snapshot> entry : states.entrySet()) {
                Snapshot s = entry.getValue();
                if (world.getTotalWorldTime() - s.time > 80)
                    continue;
                if (s.runState == StfrReactor.RunState.REACTION_LOSS.getId()
                        || s.runState == StfrReactor.RunState.UNDERLOAD.getId()) {
                    double t = s.ticks + world.getTotalWorldTime() - s.time + event.getRenderPartialTicks();
                    if (s.runState == StfrReactor.RunState.UNDERLOAD.getId() || t >= 1780) {
                        double distance = Math.sqrt(camera.getDistanceSqToCenter(BlockPos.fromLong(entry.getKey())));
                        double gain = .065 * Math.max(0, 1 - distance / 70);
                        double phase = (world.getTotalWorldTime() + event.getRenderPartialTicks()) * 2.9
                                + (entry.getKey() & 255);
                        pitch += (Math.sin(phase) + .3 * Math.sin(phase * 1.71)) * gain;
                        yaw += Math.sin(phase * 1.31) * gain * .3;
                    }
                    continue;
                }
                double speed = s.velocity;
                if (s.runState == StfrReactor.RunState.SHUTDOWN_FAILURE.getId() && s.recoveryTicks >= 990) {
                    double elapsed = world.getTotalWorldTime() - s.time + event.getRenderPartialTicks();
                    speed *= Math.max(0, 1400 - s.recoveryTicks - elapsed) / Math.max(1D, 1400 - s.recoveryTicks);
                }
                BlockPos center = BlockPos.fromLong(entry.getKey());
                double distance = Math.sqrt(camera.getDistanceSqToCenter(center));
                double vibration = StfrRotorVibration.amplitude(speed, distance);
                double time = world.getTotalWorldTime() + event.getRenderPartialTicks();
                double phase = StfrRotorVibration.phase(speed, time);
                if (s.runState == StfrReactor.RunState.TURBINE_OVERHEAT.getId()) {
                    double tick = s.ticks + Math.max(0, time - s.time);
                    if (StfrTurbineOverheat.nominal(tick))
                        continue;
                    vibration = .3 * vibration
                            + StfrTurbineOverheat.backgroundVibration(tick) * Math.max(0, 1 - distance / 100);
                    phase = time * 3.4;
                } else if (s.runState == StfrReactor.RunState.CORE_VAPORIZING.getId()) {
                    double tick = s.ticks + Math.max(0, time - s.time);
                    vibration = (.3 * vibration + .065 * Math.max(0, 1 - distance / 100))
                            * StfrCoreVaporizingState.remainingRotors(tick) / 6;
                    phase = time * 3.4;
                }
                double amplitude = weight * shakeGain(world, entry.getKey(), visualWorld, states) * vibration;
                phase += entry.getKey() & 255;
                pitch += Math.sin(phase) * amplitude;
                yaw += Math.sin(phase * 1.37) * amplitude * .65;
                roll += Math.sin(phase * .73) * amplitude * .4;
            }
        }
        event.setPitch(event.getPitch() + (float) pitch);
        event.setYaw(event.getYaw() + (float) yaw);
        event.setRoll(event.getRoll() + (float) roll);
    }
}
