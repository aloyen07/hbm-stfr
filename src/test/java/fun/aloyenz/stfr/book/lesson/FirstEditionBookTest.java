package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;

final class FirstEditionBookTest {

    @Test
    void appendixLabelsAndMonitorIdentifiersMatchBothEditionsOfTheText() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/hbmstfr/books/first/book.json")) {
            var data = new JsonParser().parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(10, Appendices.Tab.values().length);
            var ids = new HashSet<String>();
            for (String lang : new String[]{"ru", "en"}) {
                var text = data.getAsJsonObject(lang);
                for (var tab : Appendices.Tab.values()) {
                    for (String prefix : new String[]{"tab", "tabHint", "headers"})
                        assertFalse(text.get(prefix + tab.ordinal()).getAsString().isBlank());
                }
                var current = new HashSet<String>();
                for (String line : text.get("monitorRows").getAsString().split("\n")) {
                    String id = line.split("\\|")[1];
                    assertTrue(current.add(id), id);
                    assertEquals("ok", StfrMonitorText.expandValues(id, token -> "ok"), id);
                }
                assertTrue(current.size() > 70);
                if (ids.isEmpty())
                    ids.addAll(current);
                assertEquals(ids, current);
                for (var entry : text.entrySet())
                    if (entry.getKey().contains("_lesson"))
                        assertFalse(entry.getValue().getAsString()
                                .matches(".*(STARTUP_FAILURE|SHUTDOWN_FAILURE|REACTION_LOSS).*"));
                assertFalse(text.has("reference"));
                assertNull(getClass().getResource("/assets/hbmstfr/books/operator_" + lang + ".md"));
            }
        }
    }

    @Test
    void searchIgnoresCaseAndOptionalDots() {
        assertEquals("разъем", Appendices.normalize("Разъём"));
        assertEquals("$ctemp", Appendices.normalize("$CTEMP"));
    }
}
