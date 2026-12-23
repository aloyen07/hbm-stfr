package fun.aloyenz.stfr.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.*;
import net.minecraft.entity.Entity;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.client.render.StfrClientVisuals;
import fun.aloyenz.stfr.sound.StfrSceneSounds;

@Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)
public final class StfrOverheatSound extends PositionedSound implements ITickableSound {

    private final ISound source;
    private final float ceiling;
    private float range;

    private StfrOverheatSound(ISound source, float ceiling) {
        super(source.getSoundLocation(), source.getCategory());
        this.source = source;
        this.ceiling = ceiling;
        xPosF = source.getXPosF();
        yPosF = source.getYPosF();
        zPosF = source.getZPosF();
        attenuationType = AttenuationType.NONE;
    }

    @SubscribeEvent
    public static void mix(PlaySoundEvent event) {
        ISound source = event.getResultSound();
        if (!(source instanceof PositionedSoundRecord) || source.getAttenuationType() != AttenuationType.LINEAR)
            return;
        ResourceLocation id = source.getSoundLocation();
        float ceiling;
        if (id.equals(SoundEvents.ENTITY_ZOMBIE_VILLAGER_CONVERTED.getSoundName()))
            ceiling = .42F;
        else if (id.equals(StfrSceneSounds.get("rumbling").getSoundName()))
            ceiling = .80F;
        else if (id.equals(SoundEvents.ENTITY_LIGHTNING_THUNDER.getSoundName()))
            ceiling = .63F;
        else if (id.equals(StfrSceneSounds.get("explosion.shieldboom").getSoundName())
                || id.equals(StfrSceneSounds.get("explosion.bang2").getSoundName()))
            ceiling = .65F;
        else
            return;
        BlockPos center = new BlockPos(source.getXPosF(), source.getYPosF(), source.getZPosF());
        if (StfrClientVisuals.turbineOverheating(Minecraft.getMinecraft().world, center))
            event.setResultSound(new StfrOverheatSound(source, ceiling));
    }

    @Override
    public SoundEventAccessor createAccessor(SoundHandler handler) {
        SoundEventAccessor accessor = source.createAccessor(handler);
        sound = source.getSound();
        // Vanilla derives the audible radius from the unclamped volume.
        range = 16 * Math.max(1, source.getVolume());
        update();
        return accessor;
    }

    @Override
    public float getPitch() {
        return source.getPitch();
    }

    @Override
    public float getVolume() {
        return volume;
    }

    @Override
    public void update() {
        Entity listener = Minecraft.getMinecraft().getRenderViewEntity();
        if (listener == null)
            return;
        double distance = listener.getPositionEyes(1).distanceTo(new Vec3d(xPosF, yPosF, zPosF));
        volume = Math.min(ceiling, source.getVolume()) * Math.max(0, 1 - (float) distance / range);
    }

    @Override
    public boolean isDonePlaying() {
        // SoundManager removes one-shot sounds when the sample ends.
        return false;
    }
}
