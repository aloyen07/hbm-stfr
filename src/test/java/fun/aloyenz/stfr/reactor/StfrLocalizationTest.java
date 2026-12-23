package fun.aloyenz.stfr.reactor;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorLayouts;
import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;
import fun.aloyenz.stfr.reactor.simulation.Practicum;
import fun.aloyenz.stfr.reactor.timelines.StfrEmergencyTimeline;

class StfrLocalizationTest {

    private static final Pattern ARGUMENT = Pattern.compile("%(?:[0-9]+\\$)?[sd]");
    private static final String SIMULATOR = "book.hbmstfr.simulator.";

    private static Map<String, String> translations(String locale) throws IOException {
        Map<String, String> result = new HashMap<>();
        try (InputStream input = StfrLocalizationTest.class
                .getResourceAsStream("/assets/hbmstfr/lang/" + locale + ".lang");
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(Objects.requireNonNull(input), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                int split = line.indexOf('=');
                if (split < 1 || line.startsWith("#"))
                    continue;
                String key = line.substring(0, split);
                assertNull(result.put(key, line.substring(split + 1)), key);
            }
        }
        return result;
    }

    private List<String> arguments(String value) {
        var matcher = ARGUMENT.matcher(value.replace("%%", ""));
        List<String> args = new ArrayList<>();
        while (matcher.find())
            args.add(matcher.group());
        Collections.sort(args);
        return args;
    }

    @Test
    void translationsAgreeAndCoverEveryEventAndTask() throws IOException {
        var en = translations("en_us");
        var ru = translations("ru_ru");
        assertEquals(en.keySet(), ru.keySet());
        for (String key : en.keySet())
            assertEquals(arguments(en.get(key)), arguments(ru.get(key)), key);
        for (var event : StfrEmergencyTimeline.EVENTS)
            assertTrue(en.containsKey(event.translationKey()), event.translationKey());
        for (var task : Practicum.Task.values()) {
            assertTrue(en.containsKey(SIMULATOR + task.titleKey()));
            assertTrue(en.containsKey(SIMULATOR + task.rulesKey()));
        }
    }

    @Test
    void monitorTemplatesRemainEditableAndKeepTheSameTelemetry() throws IOException {
        for (String locale : List.of("ru_ru", "en_us")) {
            var text = translations(locale);
            for (int i = 0; i <= StfrMonitorLayouts.count(); i++) {
                String[] layout = StfrMonitorLayouts.lines(i);
                assertTrue(StfrMonitorLayouts.builtIn(layout));
                for (String line : layout) {
                    String template = StfrMonitorLayouts.localize(line, (key, args) -> {
                        assertEquals(args.length, arguments(text.get(key)).size(), key);
                        return String.format(Locale.ROOT, text.get(key), args);
                    });
                    assertTrue(StfrMonitorText.valid(template), template);
                    String expanded = StfrMonitorText.expandValues(line, t -> "42");
                    String output = StfrMonitorLayouts.localize(expanded,
                            (key, args) -> String.format(Locale.ROOT, text.get(key), args));
                    assertEquals(StfrMonitorText.expandValues(template, t -> "42"), output.replace('&', '§'));
                }
            }
        }
        String custom = "&aВвод $FUEL";
        assertEquals(custom, StfrMonitorLayouts.localize(custom, (key, args) -> fail(key)));
    }

    @Test
    void simulatorUsesResourceKeys() throws IOException {
        var en = translations("en_us");
        Pattern calls = Pattern.compile("\\b(tr|words)\\(\"([^\"]+)\"(?:,\\s*(\\d+))?");
        Pattern literal = Pattern.compile("\"[^\"\\n]*[А-ЯЁа-яё]");
        try (var files = Files.walk(Paths.get("src/main/java"))) {
            for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                assertFalse(literal.matcher(source).find(), file.toString());
                if (!file.getParent().endsWith("book/simulator"))
                    continue;
                var callsInFile = calls.matcher(source);
                while (callsInFile.find()) {
                    String key = SIMULATOR + callsInFile.group(2);
                    if (callsInFile.group(1).equals("tr"))
                        assertTrue(en.containsKey(key), key);
                    else
                        for (int i = 0; i < Integer.parseInt(callsInFile.group(3)); i++)
                            assertTrue(en.containsKey(key + "." + i), key);
                }
            }
        }
    }
}
