package fun.aloyenz.stfr.config;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Split the original file once, preserving shared settings and legacy numerical values. */
public final class StfrLegacyConfig {

    private static final Set<String> KEYS = new HashSet<>(
            Arrays.asList("heliumPlasmaDensityFactor", "deuteriumHeliumYield", "tritiumHeliumYield",
                    "helium3HeliumYield", "directHePerMw", "maxOnlineGenerationPerTick"));
    private StfrLegacyConfig() {
    }

    public static Configuration prepare(File mainFile) {
        File oldFile = new File(mainFile.getParentFile(), "hbmstfr-legacy.cfg");
        try {
            Files.createDirectories(mainFile.getParentFile().toPath());
            if (mainFile.isFile() && !oldFile.exists())
                Files.move(mainFile.toPath(), oldFile.toPath());
            Configuration legacy = new Configuration(oldFile);
            legacy.load();
            Configuration shared = new Configuration(mainFile);
            shared.load();
            for (String category : new ArrayList<>(legacy.getCategoryNames())) {
                for (String key : new ArrayList<>(legacy.getCategory(category).keySet())) {
                    if (category.equals("reactor") && KEYS.contains(key))
                        continue;
                    Property value = legacy.getCategory(category).remove(key);
                    if (!shared.hasKey(category, key))
                        shared.getCategory(category).put(key, value);
                }
                if (legacy.getCategory(category).isEmpty())
                    legacy.removeCategory(legacy.getCategory(category));
            }
            // Also clean physics properties left in a shared file by an interrupted migration.
            for (String key : KEYS)
                if (shared.hasKey("reactor", key)) {
                    Property value = shared.getCategory("reactor").remove(key);
                    if (!legacy.hasKey("reactor", key))
                        legacy.getCategory("reactor").put(key, value);
                }
            shared.save();
            legacy.save();
            return legacy;
        } catch (IOException error) {
            throw new IllegalStateException("Cannot migrate STFR config without losing values", error);
        }
    }
}
