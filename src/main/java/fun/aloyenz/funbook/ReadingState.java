package fun.aloyenz.funbook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;

/** Per-profile client state. Preview runs never read or write the player's file. */
public final class ReadingState {

    public String page = "cover";
    public Map<String, Integer> lessonSteps = new HashMap<>();
    public int materialsPage, sceneStep, networkStep;
    public Set<String> checked = new HashSet<>();
    public Long selected;
    public String highlight;
    public boolean group;
    public Set<String> visited = new HashSet<>();
    public int mode, layer = 1;
    public float yaw = 35, pitch = 28, zoom = 1, dx, dy;
    private transient File file;

    public static ReadingState load(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        File file = new File(mc.gameDir, "funbook/" + mc.player.getUniqueID() + "/" + name + ".json");
        ReadingState s = null;
        if (file.isFile()) {
            try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                s = new Gson().fromJson(r, ReadingState.class);
            } catch (IOException | RuntimeException e) {
                LogManager.getLogger().warn("Cannot read {}", file, e);
            }
        }
        if (s == null)
            s = new ReadingState();
        s.file = file;
        return s;
    }

    public void save() {
        if (file == null)
            return;
        try {
            Files.createDirectories(file.getParentFile().toPath());
            Files.write(file.toPath(), new Gson().toJson(this).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            LogManager.getLogger().warn("Cannot save {}", file, e);
        }
    }
}
