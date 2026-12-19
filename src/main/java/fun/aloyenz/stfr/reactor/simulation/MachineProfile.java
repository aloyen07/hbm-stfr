package fun.aloyenz.stfr.reactor.simulation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.reactor.composite.CompositeConfig;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.cooling.HbmSteamRecipe;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

/** Settings normally discovered from HBM at server startup. One immutable configuration per run. */
public final class MachineProfile {

    int water = 1, steam = 100;
    boolean directGeneration = true;
    Map<String, Double> inlets = new LinkedHashMap<>();
    transient SteamRecipe recipe;

    public MachineProfile() {
        inlets.put("COOLANT", 20D);
        inlets.put("PERFLUOROMETHYL", 15D);
        inlets.put("SODIUM", 400D);
        inlets.put("LEAD", 350D);
    }

    public static void export(Path folder) throws IOException {
        var machine = new MachineProfile();
        SteamRecipe recipe = HbmSteamRecipe.resolve();
        if (recipe == null)
            throw new IOException("Missing HBM WATER / STEAM recipe");
        machine.water = recipe.water();
        machine.steam = recipe.steam();
        machine.directGeneration = StfrConfig.directGeneration;
        machine.inlets.clear();
        var config = StfrCoolingConfig.current();
        for (var p : config.secondary)
            if (p.enabled)
                machine.inlets.put(p.fluid, p.inlet);
        var gson = new GsonBuilder().setPrettyPrinting().create();
        Files.write(folder.resolve("machine.json"), gson.toJson(machine).getBytes(StandardCharsets.UTF_8));
        Files.write(folder.resolve("coolants.json"), gson.toJson(config).getBytes(StandardCharsets.UTF_8));
        CompositeConfig.export(folder, CompositeRegistry.current());
    }

    public static MachineProfile load(Path folder) throws IOException {
        StfrCoolingConfig cfg = StfrCoolingConfig.defaults();
        MachineProfile machine = new MachineProfile();
        if (folder != null) {
            if (!Files.isDirectory(folder))
                throw new IOException("Missing config directory " + folder);
            CompositeRegistry.install(CompositeConfig.readOnly(folder));
            Path file = folder.resolve("coolants.json");
            if (Files.exists(file))
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    cfg = StfrCoolingConfig.parse(r);
                }
            file = folder.resolve("machine.json");
            if (Files.exists(file))
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    machine = new Gson().fromJson(r, MachineProfile.class);
                }
        }
        machine.recipe = new SteamRecipe(machine.water, machine.steam);
        for (var p : cfg.secondary)
            if (p.enabled) {
                Double inlet = machine.inlets.get(p.fluid);
                if (inlet == null || !Double.isFinite(inlet) || inlet >= p.fullPowerTemperature)
                    throw new IllegalArgumentException(
                            "machine.json: missing/invalid inlet temperature for " + p.fluid);
                p.inlet = inlet;
            }
        StfrCoolingConfig.install(cfg);
        return machine;
    }
}
