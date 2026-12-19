package fun.aloyenz.stfr.reactor.composite;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.google.gson.*;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;

/** The bundled editable JSON is the single source of default physics data. */
final class CompositeDefaults {

    private CompositeDefaults() {
    }

    static CompositeCatalog create() {
        Gson gson = new Gson();
        Settings settings = gson.fromJson(read("reactor.json"), Settings.class);
        Substance[] substances = gson.fromJson(read("substances.json").getAsJsonArray("substances"), Substance[].class);
        Reaction[] reactions = gson.fromJson(read("reactions.json").getAsJsonArray("reactions"), Reaction[].class);
        Map<String, Output> outputs = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : read("outputs.json").getAsJsonObject("outputs").entrySet())
            outputs.put(entry.getKey(), gson.fromJson(entry.getValue(), Output.class));
        return new CompositeCatalog(settings, Arrays.asList(substances), Arrays.asList(reactions), outputs);
    }

    private static JsonObject read(String file) {
        InputStream stream = CompositeDefaults.class.getResourceAsStream("/assets/hbmstfr/config/" + file);
        if (stream == null)
            throw new IllegalStateException("Missing bundled STFR config: " + file);
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read bundled STFR config: " + file, error);
        }
    }
}
