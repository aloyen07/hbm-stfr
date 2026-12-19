package fun.aloyenz.stfr.ai.workspace;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

import com.google.gson.GsonBuilder;

import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.simulation.MachineProfile;
import fun.aloyenz.stfr.reactor.simulation.PhysicsTrace;
import fun.aloyenz.stfr.reactor.simulation.ReactorEnvironment;
import fun.aloyenz.stfr.reactor.simulation.ReactorScenario;

public final class Workspace {

    private Workspace() {
    }

    public static void run(String[] args) throws Exception {
        Map<String, String> opts = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            if (args[i].equals("--help")) {
                System.out.println(
                        "--mode console|simulate|preset|benchmark|training|verify|replay [--scenario name|path.json] "
                                + "[--config dir] [--ticks N] [--workers N] [--reactors N] [--csv path] "
                                + "[--trace file] [--frame N|random] [--variation 0..50] [--seed N]");
                System.out.println(String.join(", ", ReactorScenario.PRESETS));
                return;
            }
            if (i + 1 == args.length
                    || !Arrays.asList("--mode", "--scenario", "--config", "--ticks", "--workers", "--reactors", "--csv",
                            "--trace", "--frame", "--variation", "--seed").contains(args[i])
                    || opts.put(args[i], args[i + 1]) != null)
                throw new IllegalArgumentException("Invalid argument " + args[i]);
        }
        String mode = opts.getOrDefault("--mode", "console");
        Path folder = opts.containsKey("--config") ? Paths.get(opts.get("--config")) : null;
        boolean resume = opts.containsKey("--trace") && !mode.equals("replay");
        if (!resume && (opts.containsKey("--frame") || opts.containsKey("--variation") || opts.containsKey("--seed")))
            throw new IllegalArgumentException("Episode options require --trace outside replay");
        if (resume) {
            if (mode.equals("verify") || mode.equals("preset"))
                throw new IllegalArgumentException("Unexpected --trace");
            if (!opts.containsKey("--scenario"))
                throw new IllegalArgumentException("Specify --scenario for capsule layout and pipe throughput");
            if (folder == null)
                folder = Paths.get(opts.get("--trace")).toAbsolutePath().getParent();
        }
        if (mode.equals("replay")) {
            if (!opts.containsKey("--trace"))
                throw new IllegalArgumentException("Expected --trace path");
            Path trace = Paths.get(opts.get("--trace")).toAbsolutePath();
            MachineProfile profile = MachineProfile.load(folder == null ? trace.getParent() : folder);
            System.out.println("PASS trace, " + PhysicsTrace.replay(trace, profile) + " frames");
            return;
        }
        MachineProfile profile = MachineProfile.load(folder);
        if (mode.equals("verify")) {
            if (folder != null)
                throw new IllegalArgumentException(
                        "Bundled reference uses stock configs. Use replay for custom recordings.");
            verify(profile);
            return;
        }
        int steps = number(opts, "--ticks", 1000, 100000000);
        int workers = number(opts, "--workers", Math.min(8, Runtime.getRuntime().availableProcessors()), 128);
        int count = number(opts, "--reactors", workers, 8192);
        ReactorScenario scenario = ReactorScenario.load(opts.getOrDefault("--scenario", "dd_nominal"));
        if (mode.equals("preset")) {
            System.out.println(new GsonBuilder().setPrettyPrinting().create().toJson(scenario));
            return;
        }
        LongFunction<ReactorEnvironment> factory;
        if (resume) {
            String selection = opts.getOrDefault("--frame", "0");
            int frame = selection.equals("random") ? -1 : Integer.parseInt(selection);
            int variation = Integer.parseInt(opts.getOrDefault("--variation", "0"));
            long seed = Long.parseLong(opts.getOrDefault("--seed", "1"));
            var episodes = new PhysicsTrace.Episodes(Paths.get(opts.get("--trace")), profile);
            factory = id -> episodes.start(scenario, frame, seed + id * 0x9E3779B97F4A7C15L, variation);
        } else
            factory = id -> new ReactorEnvironment(scenario, profile, id);
        if (mode.equals("simulate") || mode.equals("console")) {
            var env = factory.apply(0);
            if (mode.equals("console"))
                console(env, profile);
            else {
                if (opts.containsKey("--csv"))
                    export(env, Paths.get(opts.get("--csv")), steps);
                else
                    env.step(steps);
                status(env);
            }
            return;
        }
        if (!mode.equals("training") && !mode.equals("benchmark"))
            throw new IllegalArgumentException("Unknown mode " + mode);
        try (var pool = new SimulationPool(count, workers, factory)) {
            switch (mode) {
                case "training" -> BinaryTransport.run(pool, System.in, System.out);
                case "benchmark" -> {
                    pool.advance(Math.min(steps, 100), true);
                    for (int i = 0; i < count; i++)
                        pool.reset(i);
                    long start = System.nanoTime();
                    long total = pool.advance(steps, true);
                    double sec = (System.nanoTime() - start) * 1e-9;
                    System.out.printf(Locale.ROOT, "workers=%d reactors=%d ticks=%d seconds=%.3f ticks/s=%.0f%n",
                            Math.min(workers, count), count, total, sec, total / sec);
                }
                default -> throw new IllegalArgumentException("Unknown mode " + mode);
            }
        }
    }

    private static int number(Map<String, String> opts, String key, int fallback, int max) {
        int n = Integer.parseInt(opts.getOrDefault(key, Integer.toString(fallback)));
        if (n < 1 || n > max)
            throw new IllegalArgumentException(key + " outside 1.." + max);
        return n;
    }

    private static void status(ReactorEnvironment env) {
        var row = env.observation();
        System.out.printf(Locale.ROOT, "%s   tick %d   %,d HE/t   warnings 0x%08x%n", env.status(), env.ticks(),
                row.get("generatedHE").longValue(), row.get("warnings").intValue());
        System.out.printf(Locale.ROOT, "Core   T %12.2f   P %12.2f   RPM %9.2f   shield %6.2f%%%n",
                row.get("coreTemperature"), row.get("pressure"), row.get("rpm"), row.get("shield"));
        System.out.printf(Locale.ROOT, "Case   T %12.2f   P %12.2f   water %.0f   steam %.0f   products %.0f mB%n",
                row.get("caseTemperature"), row.get("casePressure"), row.get("water"), row.get("steam"),
                row.get("products"));
        System.out.printf(Locale.ROOT, "Loop   cold %.0f   hot %.0f mB   circulation %.2f   open %.2f%n",
                row.get("cold"), row.get("hot"), row.get("circulation"), row.get("open"));
        for (var e : row.entrySet())
            if (e.getKey().startsWith("core.") && e.getValue() > 0)
                System.out.printf(Locale.ROOT, "  %-22s  %13.4f mu%n", e.getKey().substring(5), e.getValue());
    }

    private static void console(ReactorEnvironment env, MachineProfile profile) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        System.out.println("STFR workspace. Type help for commands.");
        while (true) {
            System.out.print("STFR> ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null)
                return;
            String[] a = line.trim().split("\\s+", 2);
            String value = a.length > 1 ? a[1] : "";
            try {
                switch (a[0]) {
                    case "exit", "quit" -> {
                        return;
                    }
                    case "help" -> System.out.println("scenario NAME, fuel SIDE ID MB, input SIDE N, lock SIDE 0|1, "
                            + "simulate N, status, telemetry, presets, section SIDE 0|1, export FILE, shutdown, exit, "
                            + String.join(", ", ControlLayout.ACTIONS));
                    case "scenario" -> env = new ReactorEnvironment(ReactorScenario.load(value), profile, 0);
                    case "simulate" -> {
                        env.step(Integer.parseInt(value));
                        status(env);
                    }
                    case "export" -> export(env, Paths.get(value), 0);
                    case "status" -> status(env);
                    case "telemetry" -> System.out.println(env.observation());
                    case "presets" -> System.out.println(String.join(", ", ReactorScenario.PRESETS));
                    case "" -> {
                    }
                    default -> env.command(line);
                }
            } catch (IOException | RuntimeException e) {
                System.err.println(e.getMessage());
            }
        }
    }

    private static void export(ReactorEnvironment env, Path file, int ticks) throws IOException {
        try (var w = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
            w.write(String.join(",", env.observation().keySet()));
            w.newLine();
            for (int i = 0;; i++) {
                w.write(env.observation().values().stream().map(String::valueOf).collect(Collectors.joining(",")));
                w.newLine();
                if (i == ticks || env.done())
                    break;
                env.step(1);
            }
        }
    }

    /** Reference sampled from the pre-extraction game code (0681675), with HBM fluid fixtures. */
    private static void verify(MachineProfile profile) throws IOException {
        try (var r = new BufferedReader(
                new InputStreamReader(Workspace.class.getResourceAsStream("/assets/hbmstfr/presets/reference.csv"),
                        StandardCharsets.UTF_8))) {
            String[] names = r.readLine().split(",");
            ReactorEnvironment env = null;
            String current = "";
            int checks = 0;
            for (String line; (line = r.readLine()) != null;) {
                String[] row = line.split(",");
                if (!current.equals(row[0])) {
                    current = row[0];
                    env = new ReactorEnvironment(ReactorScenario.load(current), profile, 0);
                }
                env.step(Integer.parseInt(row[1]) - (int) env.ticks());
                var actual = env.observation();
                for (int i = 1; i < names.length; i++) {
                    double expected = Double.parseDouble(row[i]), value = actual.get(names[i]);
                    if (!(Math.abs(value - expected) <= Math.max(1, Math.abs(expected)) * 1e-9))
                        throw new IllegalStateException(current + " tick " + row[1] + " " + names[i] + ": expected "
                                + expected + ", got " + value);
                    checks++;
                }
            }
            System.out.println("PASS physical reference 0681675, " + checks + " comparisons");
        }
    }
}
