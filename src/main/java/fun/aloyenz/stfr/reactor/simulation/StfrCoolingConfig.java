package fun.aloyenz.stfr.reactor.simulation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.hbm.inventory.fluid.FluidType;

/** Server-side coolant recipes. Fluid identities and output ratios come from HBM. */
public final class StfrCoolingConfig {

    public static int leakRate() {
        return current().leakMbPerTick;
    }

    private static final String FILE = "coolants.json";
    private static volatile StfrCoolingConfig active = defaults();
    int schemaVersion, leakMbPerTick, heaterHePerTick, holdHePerTick, drainHePerHeat;
    double ambientTemperature, compositeTransferExponent;
    Primary primary;
    Profile[] secondary;

    static class Primary {

        int maxHeatRemovalPerTick, heatPerMb;
        double boilingTemperature, transferDivisor;
    }

    static final class Profile {

        String fluid;
        boolean enabled;
        int maxHeatRemovalPerTick, heatPerMb, circulationTicks, pumpHePerTick, freezeTicks, thawTicks;
        double freezingTemperature, fullPowerTemperature;
        transient double inlet;
        transient HbmCoolants.Binding binding = new HbmCoolants.Binding();

        void bind(FluidType cold, FluidType hot) {
            binding.cold = cold;
            binding.hot = hot;
            inlet = cold.temperature;
        }
    }

    /** Read-only snapshot for the operator book. */
    public record Coolant(String fluid, int heat, int limit, double freeze, double full, int pump) {

    }

    public static List<Coolant> catalog() {
        List<Coolant> rows = new ArrayList<>();
        for (Profile p : active.secondary) {
            if (p.enabled)
                rows.add(new Coolant(p.fluid, p.heatPerMb, p.maxHeatRemovalPerTick, p.freezingTemperature,
                        p.fullPowerTemperature, p.pumpHePerTick));
        }
        return rows;
    }

    static StfrCoolingConfig current() {
        return active;
    }

    private static InputStream resource() {
        return StfrCoolingConfig.class.getResourceAsStream("/assets/hbmstfr/config/" + FILE);
    }

    static StfrCoolingConfig defaults() {
        try (Reader in = new InputStreamReader(resource(), StandardCharsets.UTF_8)) {
            return parse(in);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public static void load(Path directory) {
        Path file = directory.resolve(FILE);
        try {
            Files.createDirectories(directory);
            if (!Files.exists(file))
                try (InputStream in = resource()) {
                    Files.copy(in, file);
                }
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                StfrCoolingConfig config = parse(in);
                config.resolve();
                active = config;
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(file.toString(), ex);
        }
    }

    static StfrCoolingConfig parse(Reader reader) {
        StfrCoolingConfig c = new Gson().fromJson(reader, StfrCoolingConfig.class);
        if (c == null || c.schemaVersion != 1 || c.primary == null || c.secondary == null || c.primary.heatPerMb <= 0
                || c.primary.maxHeatRemovalPerTick < c.primary.heatPerMb || !(c.primary.transferDivisor >= 1)
                || !Double.isFinite(c.primary.transferDivisor) || !Double.isFinite(c.primary.boilingTemperature)
                || !Double.isFinite(c.ambientTemperature)
                || !(c.compositeTransferExponent >= 0 && c.compositeTransferExponent <= 3) || c.heaterHePerTick <= 0
                || c.holdHePerTick <= 0 || c.drainHePerHeat <= 0 || c.leakMbPerTick < 0)
            throw new IllegalArgumentException(FILE + ": invalid cooling settings");
        Set<String> names = new HashSet<>();
        for (Profile p : c.secondary) {
            if (p == null || p.fluid == null || p.fluid.isEmpty() || !names.add(p.fluid))
                throw new IllegalArgumentException(FILE + ": missing or duplicate fluid");
            if (p.enabled && (p.heatPerMb <= 0 || p.maxHeatRemovalPerTick < p.heatPerMb || p.circulationTicks <= 0
                    || p.pumpHePerTick < 0 || p.freezeTicks <= 0 || p.thawTicks <= 0
                    || !Double.isFinite(p.freezingTemperature) || !Double.isFinite(p.fullPowerTemperature)
                    || (long) p.heatPerMb * c.drainHePerHeat + c.holdHePerTick > c.heaterHePerTick))
                throw new IllegalArgumentException(FILE + ": invalid limits for " + p.fluid);
        }
        return c;
    }

    void resolve() {
        HbmCoolants.resolve(this);
    }

    static void install(StfrCoolingConfig settings) {
        active = settings;
    }

    Profile find(String name) {
        for (Profile p : secondary)
            if (p.enabled && p.fluid.equals(name))
                return p;
        return null;
    }
}
