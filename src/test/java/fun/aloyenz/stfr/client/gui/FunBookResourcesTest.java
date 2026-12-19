package fun.aloyenz.stfr.client.gui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class FunBookResourcesTest {

    private InputStream resource(String name) {
        InputStream stream = getClass().getResourceAsStream("/assets/hbmstfr/books/first/" + name);
        assertNotNull(stream, name);
        return stream;
    }

    private String text(String name) throws IOException {
        try (InputStream stream = resource(name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void matchingTranslationsAndPages() throws IOException {
        JsonObject book = new JsonParser().parse(text("book.json")).getAsJsonObject();
        assertEquals(book.getAsJsonObject("ru").entrySet().stream().map(e -> e.getKey()).sorted().toList(),
                book.getAsJsonObject("en").entrySet().stream().map(e -> e.getKey()).sorted().toList());
        for (String lang : List.of("ru", "en")) {
            JsonObject strings = book.getAsJsonObject(lang);
            book.getAsJsonArray("pages").forEach(page -> assertTrue(strings.has(page.getAsString())));
            assertFalse(strings.has("sheet"));
            String[] articles = text(lang + ".md").trim().split("(?m)^---\\s*");
            assertEquals(4, articles.length);
            for (String article : articles) {
                assertTrue(article.startsWith("# "));
                assertTrue(article.contains("\n"));
            }
        }
    }

    @Test
    void everyConstructionBlockHasACard() throws IOException {
        JsonObject book = new JsonParser().parse(text("book.json")).getAsJsonObject();
        try (InputStream in = getClass().getResourceAsStream("/assets/hbmstfr/structures/stfr.json")) {
            assertNotNull(in);
            JsonObject template = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (var entry : template.getAsJsonArray("cells")) {
                String name = entry.getAsJsonObject().get("block").getAsString().split(":")[1];
                if (name.equals("air"))
                    continue;
                for (String language : List.of("ru", "en"))
                    assertTrue(book.getAsJsonObject(language).has(name), name);
            }
        }
    }

    @Test
    void artworkIsPackagedAtNativeSize() throws IOException {
        checkImage("grid", 192, 150);
        checkImage("spread", 464, 262);
        checkImage("back_cover", 224, 262);
        checkImage("cover", 224, 262);
        for (String lang : List.of("ru", "en"))
            checkImage("note_" + lang, 360, 104);
    }

    private void checkImage(String name, int width, int height) throws IOException {
        try (InputStream stream = resource(name + ".png")) {
            var image = ImageIO.read(stream);
            assertEquals(width, image.getWidth());
            assertEquals(height, image.getHeight());
        }
    }
}
