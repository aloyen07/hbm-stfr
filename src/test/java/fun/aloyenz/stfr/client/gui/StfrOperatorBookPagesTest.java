package fun.aloyenz.stfr.client.gui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

final class StfrOperatorBookPagesTest {

    @Test
    void secondEditionHasTheSameCompleteLessonsInBothLanguages() throws IOException {
        Set<String> equations = new HashSet<>();
        for (String chapter : List.of("physics", "balance", "experiments", "containment")) {
            JsonObject english = load("en_us", chapter);
            JsonObject russian = load("ru_ru", chapter);
            assertEquals(english.entrySet().size(), russian.entrySet().size());
            for (var entry : english.entrySet()) {
                String equation = entry.getKey();
                assertTrue(russian.has(equation), equation);
                assertTrue(equations.add(equation), equation);
                for (JsonObject book : List.of(english, russian))
                    for (String field : List.of("title", "intro", "note", "task"))
                        assertFalse(book.getAsJsonObject(equation).get(field).getAsString().trim().isEmpty(),
                                equation + "." + field);
            }
        }
        assertEquals(32, equations.size());
    }

    private JsonObject load(String language, String chapter) throws IOException {
        String path = "/assets/hbmstfr/books/second/" + language + "/" + chapter + ".json";
        try (InputStream stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
