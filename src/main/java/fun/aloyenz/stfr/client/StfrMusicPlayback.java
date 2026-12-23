package fun.aloyenz.stfr.client;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import paulscode.sound.SoundSystem;
import paulscode.sound.SoundSystemConfig;

import fun.aloyenz.stfr.sound.StfrMusicPolicy;

final class StfrMusicPlayback {

    private static final Logger LOG = LogManager.getLogger("STFR/Music");
    private static final Field ENGINE = engineField();
    private final String id;
    private final float pitch;
    private final StfrMusicStart start = new StfrMusicStart();
    private StfrMusicSound sound;

    StfrMusicPlayback(String id, float pitch) {
        this.id = id;
        this.pitch = pitch;
    }

    void play(SoundHandler handler) {
        sound = new StfrMusicSound(id, pitch);
        handler.playSound(sound);
    }

    void stop(SoundHandler handler) {
        handler.stopSound(sound);
    }

    boolean keepPlaying(Minecraft mc, String key) {
        SoundHandler handler = mc.getSoundHandler();
        boolean active = handler.isSoundPlaying(sound);
        if (StfrMusicPolicy.accent(id))
            return active;
        if (!active && (mc.gameSettings.getSoundLevel(SoundCategory.MASTER) == 0
                || mc.gameSettings.getSoundLevel(SoundCategory.RECORDS) == 0)) {
            LOG.debug("Music muted: {}", key);
            return false;
        }
        boolean progressed = active && start.needsProgressCheck() && progressed(handler.sndManager);
        int attempt = start.attempt();
        StfrMusicStart.Action action = start.tick(active, progressed);
        switch (action) {
            case FINISHED -> {
                return false;
            }
            case CONFIRMED -> {
                if (attempt > 1)
                    LOG.info("Music started after retry: {} attempt={}", key, attempt);
            }
            case RETRY, FAILED -> {
                LOG.warn("Music start failed: {} attempt={}/{} reason={} action={} streamingLimit={} activeStreams={}",
                        key, attempt, StfrMusicStart.MAX_ATTEMPTS, active ? "no playback progress" : "inactive source",
                        action, SoundSystemConfig.getNumberStreamingChannels(), streams(handler.sndManager));
                stop(handler);
                if (action == StfrMusicStart.Action.FAILED)
                    return false;
                play(handler);
            }
            default -> {
            }
        }
        return true;
    }

    // SoundManager.playing() includes preloading. Check the OpenAL playback cursor before confirming.
    private boolean progressed(SoundManager manager) {
        String channel = manager.invPlayingSounds.get(sound);
        if (ENGINE == null || channel == null || !sound.getSound().isStreaming())
            return true;
        try {
            SoundSystem system = (SoundSystem) ENGINE.get(manager);
            return system == null || system.millisecondsPlayed(channel) > 0;
        } catch (IllegalAccessException | RuntimeException ex) {
            LOG.warn("Cannot check playback cursor for {}, using SoundManager status", id, ex);
            return true;
        }
    }

    private static Field engineField() {
        try {
            return ReflectionHelper.findField(SoundManager.class, "sndSystem", "field_148620_e");
        } catch (RuntimeException ex) {
            LOG.warn("Music cursor unavailable, using SoundManager status", ex);
            return null;
        }
    }

    private static List<String> streams(SoundManager manager) {
        List<String> active = new ArrayList<>();
        for (ISound current : manager.invPlayingSounds.keySet())
            if (current.getSound() != null && current.getSound().isStreaming() && manager.isSoundPlaying(current))
                active.add(current.getSoundLocation().toString());
        return active;
    }
}
