package fun.aloyenz.stfr.book.simulator;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import fun.aloyenz.stfr.Tags;

/** Page text is indexed by equation so translations cannot reorder the experiments. */
final class SimulatorLessons {

    record Page(String title, String intro, String equation, String note, String task) {

    }

    private final Map<String, Page> pages = new HashMap<>();

    SimulatorLessons(Minecraft client) {
        String locale = client.getLanguageManager().getCurrentLanguage().getLanguageCode();
        for (String chapter : new String[]{"physics", "balance", "containment", "experiments"}) {
            load(client, "en_us", chapter);
            if (!locale.equals("en_us"))
                load(client, locale, chapter);
        }
    }

    private void load(Minecraft client, String locale, String chapter) {
        ResourceLocation path = new ResourceLocation(Tags.MODID, "books/second/" + locale + "/" + chapter + ".json");
        try (IResource file = client.getResourceManager().getResource(path);
                InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            JsonObject source = new JsonParser().parse(reader).getAsJsonObject();
            for (var entry : source.entrySet()) {
                JsonObject page = entry.getValue().getAsJsonObject();
                String id = entry.getKey();
                pages.put(id, new Page(page.get("title").getAsString(), page.get("intro").getAsString(), id,
                        page.get("note").getAsString(), page.get("task").getAsString()));
            }
        } catch (IOException e) {
            if (locale.equals("en_us"))
                throw new IllegalStateException("Missing simulator chapter " + path, e);
        }
    }

    Page page(String equation) {
        return pages.get(equation);
    }
}
