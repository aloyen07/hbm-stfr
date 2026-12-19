package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.*;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

import com.google.gson.Gson;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.reactor.cooling.HbmSteamRecipe;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

/** Simulation time, never wall time. Every operator edit becomes a replay boundary. */
public final class BookTimeline {

    private static final Gson JSON = new Gson();
    private final TreeMap<Long, String> frames = new TreeMap<>();
    public final TreeMap<Long, Map<String, Double>> samples = new TreeMap<>();
    public final TreeMap<Long, String> events = new TreeMap<>();
    public transient BookSimulation state;
    public long end, cursor;
    private long oldest;
    public transient boolean paused = true;

    public BookTimeline() {
    }

    public static BookTimeline fresh() {
        SteamRecipe recipe = HbmSteamRecipe.resolve();
        BookTimeline result = new BookTimeline(recipe == null ? new SteamRecipe(1, 100) : recipe);
        result.state.directGeneration = StfrConfig.directGeneration;
        result.record(null);
        return result;
    }

    BookTimeline(SteamRecipe recipe) {
        state = new BookSimulation(recipe);
        record("OFFLINE");
    }
    public Practicum attempt;
    void beginTask(Practicum task) {
        frames.clear();
        samples.clear();
        events.clear();
        oldest = cursor = end = state.ticks;
        paused = true;
        attempt = task;
        record(task.task.name());
    }

    public long first() {
        return oldest;
    }

    public void seek(long tick) {
        paused = true;
        cursor = Math.max(first(), Math.min(tick, end));
        state = JSON.fromJson(frames.floorEntry(cursor).getValue(), BookSimulation.class);
        state.restore();
        while (state.ticks < cursor && state.phase != ACCIDENT)
            state.tick();
        if (state.ticks != cursor)
            throw new IllegalStateException("Invalid checkpoint");
    }

    private void branch() {
        if (cursor == end)
            return;
        if (attempt != null)
            throw new IllegalStateException("End the attempt before branching");
        end = cursor;
        frames.tailMap(end, false).clear();
        samples.tailMap(end, false).clear();
        events.tailMap(end, false).clear();
    }

    private void record(String event) {
        state.capture();
        frames.put(cursor, JSON.toJson(state));
        samples.put(cursor, state.values());
        if (event != null)
            events.merge(cursor, event, (a, b) -> a.length() > 180 ? b : a + " / " + b);
    }

    public void changed(String event) {
        branch();
        record(event);
    }

    public void play() {
        if (state.phase != ACCIDENT) {
            branch();
            paused = false;
        }
    }

    public void step() {
        if (state.phase == ACCIDENT)
            return;
        branch();
        var previous = state.phase;
        int warnings = state.warnings;
        state.tick();
        end = cursor = state.ticks;
        if (previous != state.phase)
            record(state.phase.name());
        else if (warnings != state.warnings)
            record(state.alerts.isEmpty() ? "OK" : String.join(", ", state.alerts.values()));
        else if (cursor % 100 == 0)
            record(null);
        else if (cursor % 5 == 0)
            samples.put(cursor, state.values());
        if (state.phase == ACCIDENT)
            paused = true;
        if (attempt != null) {
            attempt.tick(state, previous);
            if (attempt.result() != Practicum.Result.ACTIVE)
                paused = true;
        }
        if (cursor - 2400 > oldest) {
            oldest = cursor - 2400;
            frames.headMap(frames.floorKey(first()), false).clear();
            samples.headMap(first(), false).clear();
            events.headMap(first(), false).clear();
        }
    }

    public boolean fastStart() {
        if (attempt != null)
            throw new IllegalStateException("Manual start required");
        if (state.phase != OFFLINE || state.working() != 6)
            return false;
        state.key = true;
        state.pulse();
        changed("KEY + SSTB");
        while (state.phase == LOCKING)
            step();
        state.breakers = 32767;
        state.pulse();
        changed("15 + SSTB");
        while (state.phase == STARTUP)
            step();
        return state.phase == RUNNING;
    }

    public static void write(Path path, Object value) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "sim", ".tmp");
        try {
            try (Writer writer = new BufferedWriter(
                    new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(tmp)), UTF_8))) {
                JSON.toJson(value, writer);
            }
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public static <T> T read(Path path, Class<T> type) throws IOException {
        try (Reader reader = new BufferedReader(
                new InputStreamReader(new GZIPInputStream(Files.newInputStream(path)), UTF_8))) {
            return JSON.fromJson(reader, type);
        }
    }

    /** Only the automatic client session may resume an assessment. */
    public static BookTimeline loadExperiment(Path path) throws IOException {
        var sim = load(path);
        sim.attempt = null;
        return sim;
    }

    public static BookTimeline load(Path path) throws IOException {
        var timeline = read(path, BookTimeline.class);
        timeline.seek(timeline.cursor);
        return timeline;
    }
}
