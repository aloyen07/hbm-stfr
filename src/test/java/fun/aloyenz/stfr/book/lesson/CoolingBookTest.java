package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

import com.google.gson.JsonParser;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

class CoolingBookTest {

    @Test
    void everyStepHasBothTranslationsAndAppendicesAreLast() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/hbmstfr/books/first/book.json")) {
            var data = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var pages = data.getAsJsonArray("pages");
            assertEquals("appendices", pages.get(pages.size() - 1).getAsString());
            for (var chapter : CoolingLesson.Chapter.values()) {
                for (String lang : List.of("en", "ru")) {
                    var entries = data.getAsJsonObject(lang);
                    for (int i = 0; i < chapter.count; i++) {
                        for (String part : List.of("_stage", "_lesson"))
                            assertFalse(entries.get(chapter.name() + part + i).getAsString().isBlank());
                    }
                }
            }
        }
    }

    @Test
    void combinedSpreadsKeepAllStepsInOrder() {
        for (var chapter : CoolingLesson.Chapter.values()) {
            int index = 0;
            for (var section : chapter.sections) {
                assertEquals(index, chapter.offset(section));
                for (int local = 0; local < section.count; local++)
                    assertEquals(section, chapter.section(index++));
            }
            assertEquals(chapter.count, index);
        }
        assertEquals(6, CoolingLesson.Chapter.circuits.count);
        assertEquals(11, CoolingLesson.Chapter.coolants.count);
    }

    @Test
    void industrialTurbineConnectsAtBaseOnBothSides() {
        var pipes = new CoolingLayout().pipes;
        // HBM east-facing turbine at (5,0,26) has side connections at X +3 and X -1.
        assertEquals(CoolingLayout.Line.STEAM, pipes.get(new BlockPos(8, 0, 24)));
        assertEquals(CoolingLayout.Line.STEAM, pipes.get(new BlockPos(4, 0, 24)));
        assertEquals(CoolingLayout.Line.SPENT, pipes.get(new BlockPos(4, 0, 28)));
        assertFalse(pipes.containsKey(new BlockPos(1, 1, 26)));
    }

    @Test
    void routesUseRealPortsAndClearMachineVolumes() throws Exception {
        var layout = new CoolingLayout();
        Set<BlockPos> ports = new HashSet<>();
        try (var in = getClass().getResourceAsStream("/assets/hbmstfr/structures/stfr.json")) {
            var data = new JsonParser().parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (var cell : data.getAsJsonArray("cells")) {
                var c = cell.getAsJsonObject();
                if (!c.get("block").getAsString().equals("hbmstfr:multi_fluid_port"))
                    continue;
                var pos = c.getAsJsonArray("pos");
                ports.add(new BlockPos(pos.get(0).getAsInt() - 14, pos.get(1).getAsInt() - 14,
                        pos.get(2).getAsInt() - 14));
            }
        }
        for (var run : layout.runs) {
            if (run.phase() <= 4)
                assertEquals(1, run.path().stream().filter(ports::contains).count());
            for (int i = 1; i < run.path().size(); i++) {
                var p = run.path().get(i);
                assertEquals(1, p.distanceSq(run.path().get(i - 1)));
                if (i + 1 < run.path().size())
                    assertEquals(run.line(), layout.pipes.get(p));
            }
        }
        for (BlockPos p : layout.pipes.keySet()) {
            for (int[] box : new int[][]{{0, -14, 0, 14, 28, 14}, {-20, 0, 1, 1, 2, 2}, {-1, 0, 20, 2, 2, 1},
                    {8, 17, 1, 1, 2, 2}, {20, 0, 1, 1, 2, 2}, {19, 0, 21, 1, 4, 1}, {-10, 0, 26, 2, 18, 2},
                    {5, 0, 26, 3, 2, 1}})
                assertFalse(Math.abs(p.getX() - box[0]) <= box[3] && p.getY() >= box[1] && p.getY() <= box[1] + box[4]
                        && Math.abs(p.getZ() - box[2]) <= box[5], p.toString());
        }
    }
}
