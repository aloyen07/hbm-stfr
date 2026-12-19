package fun.aloyenz.funbook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

public final class BookData {

    final List<String> pages = new ArrayList<>();
    final String[] articles;
    final String domain, path;
    public final String language;
    final JsonObject strings;

    public BookData(ResourceLocation directory, String language) {
        this.domain = directory.getNamespace();
        this.path = directory.getPath() + "/";
        this.language = language;
        JsonObject root = new JsonParser().parse(read(asset("book.json"))).getAsJsonObject();
        for (JsonElement page : root.getAsJsonArray("pages"))
            pages.add(page.getAsString());
        strings = root.getAsJsonObject(language);
        articles = read(asset(language + ".md")).trim().split("(?m)^---\\s*");
    }

    ResourceLocation asset(String file) {
        return new ResourceLocation(domain, path + file);
    }

    String text(String key) {
        return strings.get(key).getAsString();
    }

    private static String read(ResourceLocation id) {
        try (IResource resource = Minecraft.getMinecraft().getResourceManager().getResource(id);
                BufferedReader r = new BufferedReader(
                        new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            return String.join("\n", r.lines().toArray(String[]::new));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + id, e);
        }
    }
}
