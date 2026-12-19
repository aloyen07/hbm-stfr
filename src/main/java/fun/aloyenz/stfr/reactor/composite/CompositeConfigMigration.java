package fun.aloyenz.stfr.reactor.composite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import com.google.gson.*;
import org.apache.logging.log4j.LogManager;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Reaction;
import fun.aloyenz.stfr.reactor.fuel.StfrFluids;

/** Earlier templates enabled a confinement flag that legacy D-D never used. */
final class CompositeConfigMigration {

    private CompositeConfigMigration() {
    }

    static boolean substances(JsonObject document, CompositeCatalog defaults) {
        boolean changed = false;
        for (JsonElement element : document.getAsJsonArray("substances")) {
            JsonObject row = element.getAsJsonObject();
            var base = defaults.substances.get(row.get("id").getAsString());
            if (!row.has("exportable")) {
                row.addProperty("exportable", base != null && base.exportable);
                changed = true;
            }
            String fluid = row.has("fluid") && !row.get("fluid").isJsonNull() ? row.get("fluid").getAsString() : "";
            String updated = StfrFluids.migrateFuel(fluid);
            if (fluid.isEmpty() && base != null && base.id.endsWith("_residue"))
                updated = base.fluid;
            if (!fluid.equals(updated)) {
                row.addProperty("fluid", updated);
                changed = true;
            }
        }
        return changed;
    }

    static Set<String> normalize(Reaction[] reactions) {
        Set<String> changed = new HashSet<>();
        for (Reaction r : reactions) {
            if (r != null && "legacy_dd".equals(r.id) && "legacy_terf_dd".equals(r.model) && r.kinetics != null
                    && r.kinetics.rateConstant == 0 && r.temperature != null && "legacy".equals(r.temperature.curve)
                    && r.controls != null && r.controls.suppression && r.controls.confinement) {
                r.controls.confinement = false;
                changed.add(r.id);
            }
        }
        return changed;
    }

    static void save(Path file, Set<String> changed) throws IOException {
        if (changed.isEmpty())
            return;
        byte[] original = Files.readAllBytes(file);
        JsonObject document = new JsonParser().parse(new String(original, StandardCharsets.UTF_8)).getAsJsonObject();
        for (JsonElement value : document.getAsJsonArray("reactions")) {
            JsonObject reaction = value.getAsJsonObject();
            if (changed.contains(reaction.get("id").getAsString()))
                reaction.getAsJsonObject("controls").addProperty("confinement", false);
        }
        replace(file, document, ".pre-legacy-dd-migration.bak");
    }

    static void replace(Path file, JsonObject document, String suffix) throws IOException {
        byte[] original = Files.readAllBytes(file);
        Path backup = file.resolveSibling(file.getFileName() + suffix);
        if (!Files.exists(backup))
            Files.write(backup, original, StandardOpenOption.CREATE_NEW);
        Path temporary = Files.createTempFile(file.getParent(), "stfr-reactions-", ".tmp");
        try {
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(document) + "\n";
            Files.write(temporary, json.getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        LogManager.getLogger("HBM-STFR").info("Migrated STFR configuration in {}; original saved to {}", file, backup);
    }
}
