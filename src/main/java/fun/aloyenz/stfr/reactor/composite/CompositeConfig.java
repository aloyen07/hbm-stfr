package fun.aloyenz.stfr.reactor.composite;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import com.google.gson.*;
import com.google.gson.annotations.SerializedName;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;

/** JSON files are read as one transaction; invalid data prevents server startup. */
public final class CompositeConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private CompositeConfig() {
    }

    public static void export(Path directory, CompositeCatalog catalog) throws IOException {
        writeDefault(directory.resolve("reactor.json"), GSON.toJsonTree(catalog.settings));
        writeDefault(directory.resolve("substances.json"),
                wrapper("substances", GSON.toJsonTree(catalog.substances.values())));
        writeDefault(directory.resolve("reactions.json"), wrapper("reactions", GSON.toJsonTree(catalog.reactions)));
        writeDefault(directory.resolve("outputs.json"), wrapper("outputs", GSON.toJsonTree(catalog.outputs)));
    }

    public static CompositeCatalog load(Path directory) {
        return load(directory, true);
    }

    /** Standalone runs may use a subset of overrides and never rewrite the source files. */
    public static CompositeCatalog readOnly(Path directory) {
        return load(directory, false);
    }

    private static CompositeCatalog load(Path directory, boolean writable) {
        try {
            if (writable)
                Files.createDirectories(directory);
            CompositeCatalog defaults = CompositeDefaults.create();
            if (writable)
                writeDefault(directory.resolve("reactor.json"), GSON.toJsonTree(defaults.settings));
            JsonObject substances = wrapper("substances", GSON.toJsonTree(defaults.substances.values()));
            JsonObject reactions = wrapper("reactions", GSON.toJsonTree(defaults.reactions));
            JsonObject outputs = wrapper("outputs", GSON.toJsonTree(defaults.outputs));
            if (writable)
                writeDefault(directory.resolve("substances.json"), substances);
            if (writable)
                writeDefault(directory.resolve("reactions.json"), reactions);
            if (writable)
                writeDefault(directory.resolve("outputs.json"), outputs);
            Settings settings = !Files.exists(directory.resolve("reactor.json"))
                    ? defaults.settings
                    : read(directory.resolve("reactor.json"), Settings.class);
            Path file = directory.resolve("substances.json");
            JsonObject document = !Files.exists(file) ? substances : read(file, JsonObject.class);
            boolean changed = CompositeConfigMigration.substances(document, defaults);
            Substance[] vs = section(file, document, "substances", Substance[].class);
            Reaction[] rs = !Files.exists(directory.resolve("reactions.json"))
                    ? defaults.reactions.toArray(new Reaction[0])
                    : readSection(directory.resolve("reactions.json"), "reactions", Reaction[].class);
            JsonObject os = !Files.exists(directory.resolve("outputs.json"))
                    ? outputs.getAsJsonObject("outputs")
                    : readSection(directory.resolve("outputs.json"), "outputs", JsonObject.class);
            Map<String, Output> byName = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : os.entrySet()) {
                checkFields(e.getValue(), Output.class, "outputs.json." + e.getKey());
                byName.put(e.getKey(), GSON.fromJson(e.getValue(), Output.class));
            }
            Set<String> migrated = CompositeConfigMigration.normalize(rs);
            CompositeCatalog catalog = new CompositeCatalog(settings, Arrays.asList(vs), Arrays.asList(rs), byName);
            if (writable)
                CompositeConfigMigration.save(directory.resolve("reactions.json"), migrated);
            if (writable && changed)
                CompositeConfigMigration.replace(file, document, ".pre-products.bak");
            return catalog;
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException(
                    "Invalid STFR composite configuration in " + directory + ": " + error.getMessage(), error);
        }
    }

    private static JsonObject wrapper(String name, JsonElement values) {
        JsonObject object = new JsonObject();
        object.addProperty("schemaVersion", 1);
        object.add(name, values);
        return object;
    }

    private static void writeDefault(Path path, JsonElement value) throws IOException {
        if (!Files.exists(path))
            Files.write(path, (GSON.toJson(value) + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE_NEW);
    }

    private static <T> T read(Path path, Class<T> type) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement document = new JsonParser().parse(reader);
            checkFields(document, type, path.getFileName().toString());
            T result = GSON.fromJson(document, type);
            if (result == null)
                throw new IllegalArgumentException(path.getFileName() + ": empty document");
            return result;
        } catch (RuntimeException error) {
            throw new IllegalArgumentException(path.getFileName() + ": " + error.getMessage(), error);
        }
    }

    private static <T> T readSection(Path path, String name, Class<T> type) throws IOException {
        return section(path, read(path, JsonObject.class), name, type);
    }

    private static <T> T section(Path path, JsonObject object, String name, Class<T> type) {
        if (!object.has("schemaVersion") || object.get("schemaVersion").getAsInt() != 1 || !object.has(name))
            throw new IllegalArgumentException(path.getFileName() + ": unsupported schema or missing " + name);
        for (Map.Entry<String, JsonElement> field : object.entrySet())
            if (!field.getKey().equals("schemaVersion") && !field.getKey().equals(name))
                throw new IllegalArgumentException(path.getFileName() + ": unknown field " + field.getKey());
        checkFields(object.get(name), type, path.getFileName().toString() + "." + name);
        return GSON.fromJson(object.get(name), type);
    }

    private static void checkFields(JsonElement element, Class<?> type, String path) {
        if (type == JsonObject.class)
            return;
        if (type.isArray()) {
            if (!element.isJsonArray())
                throw new IllegalArgumentException(path + ": expected array");
            int index = 0;
            for (JsonElement child : element.getAsJsonArray())
                checkFields(child, type.getComponentType(), path + "[" + (index++) + "]");
            return;
        }
        if (!type.getName().startsWith(CompositeCatalog.class.getName() + "$"))
            return;
        if (!element.isJsonObject())
            throw new IllegalArgumentException(path + ": expected object");
        Map<String, Field> fields = new HashMap<>();
        for (Field field : type.getFields()) {
            SerializedName named = field.getAnnotation(SerializedName.class);
            fields.put(named == null ? field.getName() : named.value(), field);
        }
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            Field field = fields.get(entry.getKey());
            if (field == null)
                throw new IllegalArgumentException(path + ": unknown field " + entry.getKey());
            checkFields(entry.getValue(), field.getType(), path + "." + entry.getKey());
        }
    }

}
