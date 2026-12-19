package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class IncidentBookTest {

    @Test
    void readingsStayWithinScaleAndReachTheDisplayedOutcome() {
        for (var trace : IncidentLesson.TRACES) {
            assertEquals(trace.initial(), trace.at(0));
            assertEquals(trace.fault(), trace.at(105));
            assertEquals(trace.result(), trace.at(210));
            for (int tick = 0; tick <= 250; tick++)
                assertTrue(trace.at(tick) >= 0 && trace.at(tick) <= trace.scale());
        }
    }

    @Test
    void bothLanguagesHaveAllPhasesChecksAndLinkTargets() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/hbmstfr/books/first/book.json")) {
            var data = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var pages = new ArrayList<String>();
            for (var page : data.getAsJsonArray("pages"))
                pages.add(page.getAsString());
            int start = pages.indexOf("refuel");
            assertEquals(List.of("refuel", "incidents", "faults", "conclusion"), pages.subList(start, start + 4));
            for (String lang : new String[]{"ru", "en"}) {
                var t = data.getAsJsonObject(lang);
                for (int i = 0; i < IncidentLesson.TRACES.length; i++) {
                    for (String key : new String[]{"incidents_stage", "incidents_lesson", "incidentMeter"})
                        assertFalse(t.get(key + i).getAsString().isBlank());
                    for (int j = 0; j < 4; j++)
                        assertFalse(t.get("incidentPhase" + i + "_" + j).getAsString().isBlank());
                }
                for (int i = 0; i < Troubleshooting.TOPICS.length; i++) {
                    var link = Troubleshooting.TOPICS[i];
                    assertTrue(pages.contains(link.page()));
                    String key = link.page().equals("network") ? "net" : link.page();
                    assertTrue(t.has(key + "_stage" + link.step()));
                    assertFalse(t.get("faultName" + i).getAsString().isBlank());
                    for (int j = 0; j < 3; j++)
                        assertFalse(t.get("faultCheck" + i + "_" + j).getAsString().isBlank());
                }
            }
        }
    }
}
