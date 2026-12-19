package fun.aloyenz.stfr.config;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.nio.file.Path;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.relauncher.FMLInjectionData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StfrLegacyConfigTest {

    @TempDir
    Path directory;
    @Test
    void renamesOldConfigAndPreservesSharedAndLegacyValuesWithoutDuplication() throws Exception {
        Field home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Object previous = home.get(null);
        home.set(null, directory.toFile());
        try {
            Path file = directory.resolve("hbmstfr.cfg");
            Configuration old = new Configuration(file.toFile());
            old.get("reactor", "deuteriumHeliumYield", .9).set(.42);
            old.get("reactor", "maxOnlineGenerationPerTick", "10000000").set("123456789");
            old.get("logic", "mainframeSlots", 4).set(17);
            old.get("recipes", "disableHbmDfcYaroniteRecipe", true).set(false);
            old.save();
            for (int repeat = 0; repeat < 3; repeat++) {
                Configuration legacy = StfrLegacyConfig.prepare(file.toFile());
                Configuration shared = new Configuration(file.toFile());
                shared.load();
                assertEquals(.42, legacy.get("reactor", "deuteriumHeliumYield", .9).getDouble(), 1E-9);
                assertEquals("123456789", legacy.get("reactor", "maxOnlineGenerationPerTick", "").getString());
                assertFalse(shared.hasKey("reactor", "deuteriumHeliumYield"));
                assertEquals(17, shared.get("logic", "mainframeSlots", 4).getInt());
                assertFalse(shared.get("recipes", "disableHbmDfcYaroniteRecipe", true).getBoolean());
                assertFalse(legacy.hasCategory("logic"));
            }
        } finally {
            home.set(null, previous);
        }
    }
}
