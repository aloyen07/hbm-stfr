package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

class FuelBookTest {

    @Test
    void redstoneStopsBeforeRemovalAndTheLatchStaysClosed() {
        assertEquals(0, FuelScene.amount(17));
        assertFalse(FuelScene.powered(17));
        assertTrue(FuelScene.locked(18));
        assertEquals(100000, FuelScene.amount(118));
        assertTrue(FuelScene.powered(118));
        assertFalse(FuelScene.powered(143));
        assertTrue(FuelScene.locked(143));
        assertFalse(FuelScene.locked(158));
        for (int tick = 1; tick < 240; tick++) {
            if (FuelScene.amount(tick) > FuelScene.amount(tick - 1))
                assertTrue(FuelScene.powered(tick) && FuelScene.locked(tick));
        }
    }

    @Test
    void appendixIncludesAllActiveReactionsAndStartsWithDD() {
        var catalog = CompositeRegistry.current();
        var rows = Appendices.activeReactions(catalog);
        assertEquals(catalog.reactions.stream().filter(r -> r.enabled).count(), rows.size());
        assertTrue(rows.stream().allMatch(r -> r.enabled));
        assertTrue(rows.get(0).reactants.containsKey("deuterium"));
        assertTrue(rows.get(0).products.containsKey("helium4"));
    }

    @Test
    void reactionTableUsesActualDDYieldAndExcludesEscapingEnergy() {
        var catalog = CompositeRegistry.current();
        var rows = Appendices.activeReactions(catalog);
        double conversion = catalog.settings.electricalEfficiency * catalog.settings.hePerEnergyUnit;
        assertEquals(3.146 * conversion, Appendices.directHE(catalog, rows.get(0)), 1e-8);
        var dt = rows.stream().filter(r -> r.id.equals("dt_fusion")).findFirst().orElseThrow();
        var d = dt.energy.distribution;
        assertEquals(dt.energy.perReaction * (1 - d.neutrons - d.escape) * conversion, Appendices.directHE(catalog, dt),
                1e-8);
    }

    @Test
    void bothLanguagesHaveOneFuelSpreadAndNineSteps() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/hbmstfr/books/first/book.json")) {
            var book = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            int count = 0;
            for (var page : book.getAsJsonArray("pages"))
                if ("fuel".equals(page.getAsString()))
                    count++;
            assertEquals(1, count);
            for (String lang : new String[]{"ru", "en"}) {
                var text = book.getAsJsonObject(lang);
                for (int i = 0; i < 9; i++) {
                    assertFalse(text.get("fuel_stage" + i).getAsString().isBlank());
                    assertFalse(text.get("fuel_lesson" + i).getAsString().isBlank());
                }
            }
        }
    }
}
