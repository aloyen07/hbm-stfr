package fun.aloyenz.stfr.reactor.simulation;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

/**
 * Independent, seekable tick inputs sampled after injection, immediately before thermal integration. Restoring the
 * inputs every tick prevents one discrepancy from masking the next one.
 */
public final class PhysicsTrace {

    private PhysicsTrace() {
    }
    static final int MAGIC = 0x53544631;

    public static void header(DataOutput out, int ticks) throws IOException {
        out.writeInt(MAGIC);
        out.writeInt(ticks);
    }

    public static void before(DataOutput out, long tick, StfrCoreSimulation c, StfrThermalResources tanks,
            StfrCoolingPhysics loop, ProductInventory products, int stabilizers, double coverage, boolean breach,
            int[] settings, long energyRoom) throws IOException {
        out.writeLong(tick);
        out.writeInt(stabilizers);
        out.writeDouble(coverage);
        out.writeBoolean(breach);
        for (int setting : settings)
            out.writeInt(setting);
        out.writeLong(energyRoom);
        out.writeDouble(c.coreTemperature);
        out.writeDouble(c.caseTemperature);
        out.writeDouble(c.rotation);
        out.writeDouble(c.shield);
        out.writeDouble(c.capacitor);
        out.writeDouble(c.steamRemainder);
        out.writeDouble(c.productRemainder);
        out.writeDouble(c.pressureBonus);
        out.writeDouble(c.reactionFactor);
        out.writeDouble(c.electrodeCaptureCoverage);
        out.writeBoolean(c.flowInitialized);
        out.writeDouble(c.effectiveVent);
        out.writeDouble(c.effectivePermeability);
        out.writeDouble(c.compositeState.neutronEnergy);
        for (boolean casing : new boolean[]{false, true}) {
            var amounts = c.compositeState.amounts(casing);
            out.writeInt(amounts.size());
            for (var e : amounts.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeDouble(e.getValue());
            }
        }
        out.writeInt(tanks.waterAmount());
        out.writeInt(tanks.steamRoom());
        out.writeUTF(loop.profile == null ? "" : loop.profile.fluid);
        out.writeDouble(loop.open);
        out.writeDouble(loop.circulation);
        out.writeInt(loop.coldAmount());
        out.writeInt(loop.hotAmount());
        out.writeInt(products.components.size());
        for (var e : products.components.entrySet()) {
            out.writeUTF(e.getKey());
            out.writeInt(e.getValue().volume.getFill());
            out.writeDouble(e.getValue().pending);
        }
    }

    public static Map<String, Double> result(StfrCoreSimulation c, StfrThermalResources tanks, StfrCoolingPhysics loop,
            ProductInventory products, long he) {
        Map<String, Double> row = new LinkedHashMap<>();
        row.put("coreTemperature", c.coreTemperature);
        row.put("caseTemperature", c.caseTemperature);
        row.put("pressure", c.pressure);
        row.put("casePressure", c.casePressure);
        row.put("rotation", c.rotation);
        row.put("shield", c.shield);
        row.put("stress", c.shieldStress);
        row.put("capacitor", c.capacitor);
        row.put("power", c.reactionPower);
        row.put("electrical", c.electricalPower());
        row.put("he", (double) he);
        row.put("heatTransfer", c.heatTransferRate);
        row.put("cooling", c.coolingRate);
        row.put("water", (double) tanks.waterAmount());
        row.put("steamRoom", (double) tanks.steamRoom());
        row.put("steamRemainder", c.steamRemainder);
        row.put("productRemainder", c.productRemainder);
        row.put("cold", (double) loop.coldAmount());
        row.put("hot", (double) loop.hotAmount());
        row.put("neutronEnergy", c.compositeState.neutronEnergy);
        for (String id : CompositeRegistry.current().substances.keySet()) {
            row.put("core." + id, c.amount(id, false));
            row.put("case." + id, c.amount(id, true));
        }
        for (var e : products.components.entrySet()) {
            row.put("product." + e.getKey(), (double) e.getValue().volume.getFill());
            row.put("pending." + e.getKey(), e.getValue().pending);
        }
        return row;
    }

    public static void after(DataOutput out, Map<String, Double> values) throws IOException {
        out.writeInt(values.size());
        for (var entry : values.entrySet()) {
            out.writeUTF(entry.getKey());
            out.writeDouble(entry.getValue());
        }
    }

    private static int count(DataInput in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 100000)
            throw new IOException("Invalid trace length " + n);
        return n;
    }

    public static int replay(Path file, MachineProfile profile) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC)
                throw new IOException("Not an STFR v1 trace");
            int frames = count(in);
            if (frames == 0)
                throw new IOException("Empty trace");
            for (int i = 0; i < frames; i++) {
                try {
                    replayTick(in, profile);
                } catch (EOFException e) {
                    throw new IOException("Incomplete frame " + (i + 1) + "/" + frames, e);
                }
            }
            if (in.read() != -1)
                throw new IOException("Unexpected trailing data");
            return frames;
        }
    }

    // Keep the encoded trace shared. Each reset decodes only one frame into private mutable objects.
    public static final class Episodes {

        private final byte[] bytes;
        private final int[] offsets;
        private final MachineProfile profile;

        public Episodes(Path file, MachineProfile profile) throws IOException {
            this.profile = profile;
            bytes = Files.readAllBytes(file);
            var in = new DataInputStream(new ByteArrayInputStream(bytes));
            if (in.readInt() != MAGIC)
                throw new IOException("Not an STFR v1 trace");
            offsets = new int[count(in)];
            if (offsets.length == 0)
                throw new IOException("Empty trace");
            for (int i = 0; i < offsets.length; i++) {
                offsets[i] = bytes.length - in.available();
                replayTick(in, profile);
            }
            if (in.read() != -1)
                throw new IOException("Unexpected trailing data");
        }

        public ReactorEnvironment start(ReactorScenario scenario, int frame, long seed, int variation) {
            var rng = new Random(seed);
            int index = frame == -1 ? rng.nextInt(offsets.length) : frame;
            if (index < 0 || index >= offsets.length)
                throw new IllegalArgumentException("Expected frame 0.." + (offsets.length - 1));
            if (variation < 0 || variation > 50)
                throw new IllegalArgumentException("Expected variation 0..50");
            int offset = offsets[index];
            try {
                var in = new DataInputStream(new ByteArrayInputStream(bytes, offset, bytes.length - offset));
                Frame f = readFrame(in, profile);
                if (variation > 0)
                    f.perturb(rng, variation / 100D);
                return new ReactorEnvironment(scenario, profile, seed, f, f.integrate(profile));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    record Frame(long tick, int stabilizers, double coverage, boolean breach, int[] settings, long energyRoom,
            StfrCoreSimulation core, SimulationTanks tanks) {

        long integrate(MachineProfile profile) {
            core.tick(tanks, stabilizers, 0, settings[ControlLayout.SUPPRESSION], settings[ControlLayout.OFFSET],
                    settings[ControlLayout.PERMEABILITY], settings[ControlLayout.LASERS], settings[ControlLayout.VENT],
                    true, coverage, breach);
            var cfg = CompositeRegistry.current().settings;
            return profile.directGeneration
                    ? Math.min(energyRoom,
                            StfrElectrodeGeneration.power(core.electricalPower(), coverage, cfg.hePerEnergyUnit,
                                    cfg.maxGenerationPerTick))
                    : 0;
        }

        private static double factor(Random rng, double scale) {
            return 1 + (2 * rng.nextDouble() - 1) * scale;
        }

        void perturb(Random rng, double scale) {
            core.coreTemperature *= factor(rng, scale);
            core.caseTemperature = (core.caseTemperature + 273.15) * factor(rng, scale) - 273.15;
            // Change pressure through density. Normalize the mixture separately to keep the target density.
            double target = core.intrinsicPressure() * factor(rng, scale);
            var mix = core.compositeState;
            for (String id : new TreeSet<>(mix.amounts(false).keySet()))
                mix.set(id, false, mix.amount(id, false) * factor(rng, scale));
            double density = core.intrinsicPressure();
            if (density > 0 && target > 0)
                for (String id : mix.amounts(false).keySet())
                    mix.set(id, false, mix.amount(id, false) * target / density);
            StfrCompositeCore.sync(core);
            for (int i : new int[]{0, 1, 2, 3, 4, 5, 11})
                settings[i] = Math.min(100, (int) Math.round(settings[i] * factor(rng, scale)));
            tanks.loop.circulation *= 1 - scale * rng.nextDouble();
        }
    }

    static Frame readFrame(DataInput in, MachineProfile profile) throws IOException {
        long tick = in.readLong();
        int stabilizers = in.readInt();
        double coverage = in.readDouble();
        boolean breach = in.readBoolean();
        int[] settings = new int[ControlLayout.COUNT];
        for (int i = 0; i < settings.length; i++)
            settings[i] = in.readInt();
        long energyRoom = in.readLong();
        var c = new StfrCoreSimulation();
        c.beginStartup();
        c.ignite();
        c.coreTemperature = in.readDouble();
        c.caseTemperature = in.readDouble();
        c.rotation = in.readDouble();
        c.shield = in.readDouble();
        c.capacitor = in.readDouble();
        c.steamRemainder = in.readDouble();
        c.productRemainder = in.readDouble();
        c.pressureBonus = in.readDouble();
        c.reactionFactor = in.readDouble();
        c.electrodeCaptureCoverage = in.readDouble();
        c.flowInitialized = in.readBoolean();
        c.effectiveVent = in.readDouble();
        c.effectivePermeability = in.readDouble();
        c.compositeState.neutronEnergy = in.readDouble();
        for (boolean casing : new boolean[]{false, true})
            for (int n = count(in); n > 0; n--)
                c.compositeState.set(in.readUTF(), casing, in.readDouble());
        StfrCompositeCore.sync(c);
        var tanks = new SimulationTanks(profile.recipe);
        tanks.water = in.readInt();
        tanks.steam = 84000000 - in.readInt();
        String coolant = in.readUTF();
        if (!coolant.isEmpty()) {
            var p = StfrCoolingConfig.current().find(coolant);
            if (p == null)
                throw new IOException("Missing coolant " + coolant);
            tanks.loop.bind(p);
        }
        tanks.loop.open = in.readDouble();
        tanks.loop.circulation = in.readDouble();
        tanks.fill(in.readInt(), in.readInt());
        for (int n = count(in); n > 0; n--) {
            String name = in.readUTF();
            var part = tanks.products.components.computeIfAbsent(name,
                    id -> new ProductInventory.Component(new SimulationTanks.Volume(), id));
            part.volume.setFill(in.readInt());
            part.pending = in.readDouble();
        }
        return new Frame(tick, stabilizers, coverage, breach, settings, energyRoom, c, tanks);
    }

    private static void replayTick(DataInput in, MachineProfile profile) throws IOException {
        Frame f = readFrame(in, profile);
        long he = f.integrate(profile);
        long tick = f.tick;
        var actual = result(f.core, f.tanks, f.tanks.loop, f.tanks.products, he);
        for (int n = count(in); n > 0; n--) {
            String key = in.readUTF();
            double expected = in.readDouble();
            Double value = actual.remove(key);
            if (value == null || !Double.isFinite(expected)
                    || !(Math.abs(value - expected) <= 1e-9 * Math.max(1, Math.abs(expected))))
                throw new IOException(
                        "Divergence at tick " + tick + " " + key + ": expected " + expected + ", got " + value);
        }
        if (!actual.isEmpty())
            throw new IOException("Missing trace values " + actual.keySet());
    }
}
