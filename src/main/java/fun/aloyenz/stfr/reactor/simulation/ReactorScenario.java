package fun.aloyenz.stfr.reactor.simulation;

import java.io.*;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import com.google.gson.*;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

/** JSON scenario. Amounts in the plasma are mu, amounts in capsules and tanks are mB. */
public final class ReactorScenario {

    public static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
    public static final String[] PRESETS = {"dd_nominal", "dt_fusion", "tt_fusion", "d_he3", "he3_he3", "h_b11",
            "lithium_breeder", "balefire", "schrabidium", "bf_sb", "exotic_mixed", "cooling_failure", "fuel_starvation",
            "stabilizer_loss"};
    String coolant = "";
    double theta = 1, caseTemperature = 300, rpm = 120000, shield = 100, coverage = 1;
    long seed = 1, pumpBudget = 1000000, energyOut = Long.MAX_VALUE;
    int water = 3600000, cold = 300000, steam, hot, waterIn = 3600000, steamOut = 84000000, coldIn = 300000,
            hotOut = 300000, productOut = 600000, stabilizers = 6;
    int suppression = 50, offset = 60, permeability = 28, lasers, vent = 100, flow = 100;
    boolean heater, breached, leaking;
    Map<String, Double> core = new LinkedHashMap<>(), casing = new LinkedHashMap<>();
    Map<String, Integer> products = new LinkedHashMap<>();
    Map<String, Capsule> capsules = new LinkedHashMap<>();
    List<Event> events = new ArrayList<>();
    static final class Capsule {

        String fuel;
        int amount = 100000, input = 28;
        boolean locked = true;
    }
    static final class Event {

        int tick;
        String command;
    }

    public static ReactorScenario load(String name) throws IOException {
        InputStream stream = Arrays.asList(PRESETS).contains(name)
                ? ReactorScenario.class.getResourceAsStream("/assets/hbmstfr/presets/" + name + ".json")
                : Files.newInputStream(Paths.get(name));
        if (stream == null)
            throw new IOException("Missing scenario " + name);
        try (Reader r = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return parse(r, name);
        }
    }

    static ReactorScenario parse(Reader r, String name) {
        var json = new JsonParser().parse(r).getAsJsonObject();
        checkKeys(json, ReactorScenario.class);
        if (json.has("capsules"))
            for (var entry : json.getAsJsonObject("capsules").entrySet())
                checkKeys(entry.getValue().getAsJsonObject(), Capsule.class);
        if (json.has("events"))
            for (var event : json.getAsJsonArray("events"))
                checkKeys(event.getAsJsonObject(), Event.class);
        ReactorScenario s = new Gson().fromJson(json, ReactorScenario.class);
        if (s == null || !Double.isFinite(s.theta + s.caseTemperature + s.rpm + s.coverage + s.shield) || s.theta < 0
                || s.coverage < 0 || s.coverage > 1 || s.shield < 0 || s.shield > 100 || s.stabilizers < 0
                || s.stabilizers > 6 || s.water < 0 || s.water > 3600000 || s.steam < 0 || s.steam > 84000000
                || s.cold < 0 || s.hot < 0 || s.cold > 300000 || s.hot > 300000 || s.pumpBudget < 0 || s.energyOut < 0
                || s.offset < -100 || s.offset > 100)
            throw new IllegalArgumentException("Invalid scenario " + name);
        for (int x : new int[]{s.waterIn, s.steamOut, s.coldIn, s.hotOut, s.productOut})
            if (x < 0)
                throw new IllegalArgumentException("Negative pipe throughput");
        for (int x : new int[]{s.suppression, s.permeability, s.lasers, s.vent, s.flow})
            checkLevel(x);
        for (String id : s.core.keySet())
            substance(id);
        for (String id : s.casing.keySet())
            substance(id);
        for (var entry : s.capsules.entrySet()) {
            side(entry.getKey());
            Capsule c = entry.getValue();
            checkFuel(c.fuel, c.amount);
            checkLevel(c.input);
        }
        int previous = -1;
        for (Event event : s.events) {
            if (event.tick < 0 || event.tick < previous || event.command == null)
                throw new IllegalArgumentException("Events must be ordered by tick");
            previous = event.tick;
        }
        return s;
    }

    private static void checkKeys(JsonObject object, Class<?> type) {
        for (var e : object.entrySet()) {
            try {
                var field = type.getDeclaredField(e.getKey());
                if (!Modifier.isStatic(field.getModifiers()) && !e.getValue().isJsonNull())
                    continue;
            } catch (NoSuchFieldException ignored) {
            }
            throw new IllegalArgumentException("Invalid " + type.getSimpleName() + " field " + e.getKey());
        }
    }

    static void substance(String id) {
        if (!CompositeRegistry.current().substances.containsKey(id))
            throw new IllegalArgumentException("Unknown substance " + id);
    }

    static void checkFuel(String id, int amount) {
        substance(id);
        var s = CompositeRegistry.current().substances.get(id);
        if (s.fluid == null || s.fluid.isEmpty() || id.endsWith("_residue") || amount < 0
                || amount > ("antimatter".equals(s.kind) ? 16000 : 100000))
            throw new IllegalArgumentException("Invalid capsule " + id + " " + amount);
    }

    static int side(String name) {
        int i = Arrays.asList(SIDES).indexOf(name);
        if (i < 0)
            throw new IllegalArgumentException("Unknown side " + name);
        return i;
    }

    static int checkLevel(int x) {
        if (x < 0 || x > 100)
            throw new IllegalArgumentException("Expected 0..100");
        return x;
    }
}
