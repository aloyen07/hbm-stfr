package fun.aloyenz.stfr.reactor.composite;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.*;

class CompositeConfigTest {

    @TempDir
    Path directory;
    @Test
    void upgradesOldFuelBindingsOnceWithoutResettingCustomVenting() throws Exception {
        CompositeConfig.load(directory);
        Path file = directory.resolve("substances.json");
        JsonObject data = new JsonParser().parse(Files.readString(file)).getAsJsonObject();
        for (JsonElement element : data.getAsJsonArray("substances")) {
            JsonObject row = element.getAsJsonObject();
            row.remove("exportable");
            switch (row.get("id").getAsString()) {
                case "hydrogen" -> row.addProperty("exportable", false);
                case "balefire" -> row.addProperty("fluid", "BALEFIRE");
                case "schrabidium" -> row.addProperty("fluid", "SCHRABIDIC");
                case "balefire_residue", "schrab_residue" -> row.remove("fluid");
            }
        }
        Files.writeString(file, data.toString());
        var catalog = CompositeConfig.load(directory).substances;
        assertEquals("STFR_BALEFIRE_FUEL", catalog.get("balefire").fluid);
        assertEquals("STFR_SCHRABIDIUM_FUEL", catalog.get("schrabidium").fluid);
        assertEquals("STFR_SCHRAB_RESIDUE", catalog.get("schrab_residue").fluid);
        assertTrue(catalog.get("balefire_residue").exportable);
        assertTrue(catalog.get("tritium").exportable);
        assertFalse(catalog.get("hydrogen").exportable);
        assertFalse(catalog.get("deuterium").exportable);
        String migrated = Files.readString(file);
        CompositeConfig.load(directory);
        assertEquals(migrated, Files.readString(file));
        assertEquals(data.toString(), Files.readString(directory.resolve("substances.json.pre-products.bak")));
    }

    @Test
    void writesDefaultsAndLoadsCustomSubstancesProductsAndOutputs() throws Exception {
        CompositeCatalog first = CompositeConfig.load(directory);
        assertTrue(first.substances.containsKey("water"));
        Path path = directory.resolve("substances.json");
        JsonObject data = new JsonParser().parse(new String(Files.readAllBytes(path), StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject custom = new JsonObject();
        custom.addProperty("id", "custom_product");
        custom.addProperty("symbol", "CP");
        custom.addProperty("massPerMu", 18);
        custom.addProperty("name", "Custom product");
        data.getAsJsonArray("substances").add(custom);
        Files.write(path, new Gson().toJson(data).getBytes(StandardCharsets.UTF_8));
        Path recipes = directory.resolve("reactions.json");
        JsonObject reactions = new JsonParser().parse(new String(Files.readAllBytes(recipes), StandardCharsets.UTF_8))
                .getAsJsonObject();
        Reaction recipe = new Reaction();
        recipe.id = "custom_water_recipe";
        recipe.reactants.put("water", 1D);
        recipe.products.put("custom_product", 1D);
        reactions.getAsJsonArray("reactions").add(new Gson().toJsonTree(recipe));
        Files.write(recipes, new Gson().toJson(reactions).getBytes(StandardCharsets.UTF_8));
        CompositeCatalog result = CompositeConfig.load(directory);
        assertTrue(result.substances.containsKey("custom_product"));
        assertTrue(result.reactions.stream().anyMatch(r -> r.id.equals("custom_water_recipe")));
        assertEquals("substance.amount", result.outputs.get("DEUTERIUM").source);
    }

    @Test
    void invalidFileCannotReplaceTheActiveCatalog() throws Exception {
        CompositeCatalog active = CompositeRegistry.current();
        CompositeConfig.load(directory);
        Files.write(directory.resolve("reactions.json"), "{invalid".getBytes(StandardCharsets.UTF_8));
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> CompositeConfig.load(directory));
        assertTrue(error.getMessage().contains("reactions.json"));
        assertSame(active, CompositeRegistry.current());
    }

    @Test
    void rejectsMassImbalanceUnknownIdsAndWrongEnergySplit() {
        CompositeCatalog d = CompositeDefaults.create();
        Reaction reaction = new Reaction();
        reaction.id = "invalid";
        reaction.reactants.put("water", 1D);
        reaction.products.put("hydrogen", 1D);
        assertThrows(IllegalArgumentException.class, () -> CompositeReactionEngineTest.only(d, reaction));
        reaction.products.clear();
        reaction.products.put("missing", 1D);
        assertThrows(IllegalArgumentException.class, () -> CompositeReactionEngineTest.only(d, reaction));
        reaction.products.clear();
        reaction.products.put("water", 1D);
        reaction.energy.distribution.escape = 1;
        assertThrows(IllegalArgumentException.class, () -> CompositeReactionEngineTest.only(d, reaction));
    }

    @Test
    void selectorsAreFormattedWithoutFormulasAndBracketedTokensAreRecognized() {
        Output output = new Output();
        output.source = "core.amount";
        output.unit = "μ";
        output.precision = 2;
        assertEquals("1.50k μ", CompositeOutputs.format(1500, output));
        output.format = "scientific";
        assertEquals("1.50e+03 μ", CompositeOutputs.format(1500, output));
        assertTrue(StfrMonitorText.valid("$OUT_[DEUTERIUM]"));
        assertEquals("N/A", StfrMonitorText.expand("$OUT_[CUSTOM_NAME]", null));
        assertEquals("$OUT_[bad]", StfrMonitorText.expand("$OUT_[bad]", null));
    }

    @Test
    void unknownCatalogIdsRemainInSavedInventories() {
        CompositeInventory inv = new CompositeInventory();
        inv.add("temporarily_removed", false, 123.45);
        CompositeInventory restored = new CompositeInventory();
        restored.read(inv.write());
        assertEquals(123.45, restored.amount("temporarily_removed", false));
    }

    @Test
    void unknownFieldsAndFormulaRequestsAreRejectedWithTheirFileName() throws Exception {
        CompositeConfig.load(directory);
        Path path = directory.resolve("outputs.json");
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        JsonObject json = new JsonParser().parse(text).getAsJsonObject();
        json.getAsJsonObject("outputs").getAsJsonObject("DEUTERIUM").addProperty("formula", "1 + 1");
        Files.write(path, new Gson().toJson(json).getBytes(StandardCharsets.UTF_8));
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> CompositeConfig.load(directory));
        assertTrue(error.getMessage().contains("formula"));
        assertTrue(error.getMessage().contains("outputs.json"));
    }

    @Test
    void migratesEarlierLegacyDdTemplateAndPreservesCustomSettings() throws Exception {
        CompositeConfig.load(directory);
        Path path = directory.resolve("reactions.json");
        JsonObject document = new JsonParser().parse(new String(Files.readAllBytes(path), StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (JsonElement value : document.getAsJsonArray("reactions")) {
            JsonObject r = value.getAsJsonObject();
            if (r.get("id").getAsString().equals("legacy_dd")) {
                r.getAsJsonObject("controls").addProperty("confinement", true);
                r.addProperty("priority", 7);
                r.getAsJsonObject("products").addProperty("helium4", .42);
            }
        }
        byte[] original = new GsonBuilder().setPrettyPrinting().create().toJson(document)
                .getBytes(StandardCharsets.UTF_8);
        Files.write(path, original);
        CompositeCatalog catalog = CompositeConfig.load(directory);
        Reaction migrated = catalog.reactions.stream().filter(r -> r.id.equals("legacy_dd")).findFirst().get();
        assertFalse(migrated.controls.confinement);
        assertEquals(7, migrated.priority);
        assertEquals(.42, migrated.products.get("helium4"));
        Path backup = path.resolveSibling("reactions.json.pre-legacy-dd-migration.bak");
        assertArrayEquals(original, Files.readAllBytes(backup));
        JsonObject saved = new JsonParser().parse(new String(Files.readAllBytes(path), StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (JsonElement value : document.getAsJsonArray("reactions")) {
            JsonObject r = value.getAsJsonObject();
            if (r.get("id").getAsString().equals("legacy_dd"))
                r.getAsJsonObject("controls").addProperty("confinement", false);
        }
        assertEquals(document, saved, "Only the obsolete flag may change");
        byte[] first = Files.readAllBytes(path);
        CompositeConfig.load(directory);
        assertArrayEquals(first, Files.readAllBytes(path));
        assertArrayEquals(original, Files.readAllBytes(backup));
    }

}
