package fun.aloyenz.stfr.client.render;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.sound.StfrSceneSounds;

final class StfrOverheatCue extends PositionedSound implements ITickableSound {

    private final World world;
    private final BlockPos center;
    private final int start, end;
    private final float gain;
    private boolean done;

    static void play(World world, BlockPos center, int previous, int tick) {
        if (previous < VENT && tick >= VENT && tick < VENT_END)
            start(world, center, "vapor_steam", VENT, VENT_END, .72F);
        if (previous < MOTOR_CHARGE && tick >= MOTOR_CHARGE && tick < NOMINAL)
            start(world, center, "charge_up.motor_rampup", MOTOR_CHARGE, NOMINAL, .5F);
        if (previous < ELECTRIC_CHARGE && tick >= ELECTRIC_CHARGE && tick < NOMINAL)
            start(world, center, "charge_up.charge", ELECTRIC_CHARGE, NOMINAL, .32F);
    }

    private static void start(World world, BlockPos center, String id, int start, int end, float gain) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new StfrOverheatCue(world, center, id, start, end, gain));
    }

    private StfrOverheatCue(World world, BlockPos center, String id, int start, int end, float gain) {
        super(StfrSceneSounds.get(id), SoundCategory.AMBIENT);
        this.world = world;
        this.center = center;
        this.start = start;
        this.end = end;
        this.gain = gain;
        xPosF = center.getX() + .5F;
        yPosF = center.getY() + .5F;
        zPosF = center.getZ() + .5F;
        attenuationType = AttenuationType.NONE;
        update();
    }

    @Override
    public void update() {
        Entity listener = Minecraft.getMinecraft().getRenderViewEntity();
        int tick = StfrClientVisuals.overheatTick(world, center);
        done = listener == null || tick < start || tick >= end;
        if (done)
            return;
        double distance = Math.sqrt(listener.getDistanceSqToCenter(center));
        float fade = end == VENT_END ? Math.min(1, (end - tick) / 12F) : 1;
        volume = gain * fade * (float) Math.max(0, 1 - distance / 128);
    }

    @Override
    public boolean isDonePlaying() {
        return done;
    }
}
