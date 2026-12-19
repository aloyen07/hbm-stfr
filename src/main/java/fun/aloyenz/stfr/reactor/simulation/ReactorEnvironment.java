package fun.aloyenz.stfr.reactor.simulation;

import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.*;
import static fun.aloyenz.stfr.reactor.simulation.ReactorScenario.*;

import java.io.*;
import java.util.*;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrEmergencyRules;
import fun.aloyenz.stfr.reactor.telemetry.OperatingLimits;
import fun.aloyenz.stfr.reactor.telemetry.ThermalCurve;

/** Isolated online reactor. Each instance has one owner during a step. */
public final class ReactorEnvironment {

    final StfrCoreSimulation core;
    private boolean resumed;
    private ProtectiveStop protection;
    final SimulationTanks tanks;
    final StfrFuelFeed[] feeds = new StfrFuelFeed[6];
    final String[] fuels = new String[6];
    final int[] amounts = new int[6], controls = new int[ControlLayout.COUNT];
    final boolean[] locked = new boolean[6];
    private final ReactorScenario scenario;
    private final MachineProfile machine;
    private final Random random;
    private int event, shutdownTicks, warnings, range;
    private int disabledSides, emptySlots;
    private double peak;
    private int waterIn, steamOut, coldIn, hotOut, productOut;
    private long pumpBudget, energyOut;
    private boolean leaking, breached;
    int stabilizers;
    double coverage;
    long generated, ticks;
    StfrReactor.RunState state = ONLINE;

    public ReactorEnvironment(ReactorScenario s, MachineProfile machine, long seedOffset) {
        this(s, machine, seedOffset, null, 0);
    }

    ReactorEnvironment(ReactorScenario s, MachineProfile machine, long seedOffset, PhysicsTrace.Frame frame, long he) {
        this.machine = machine;
        scenario = s;
        random = new Random(s.seed + seedOffset);
        waterIn = s.waterIn;
        steamOut = s.steamOut;
        coldIn = s.coldIn;
        hotOut = s.hotOut;
        productOut = s.productOut;
        energyOut = s.energyOut;
        pumpBudget = s.pumpBudget;
        leaking = s.leaking;
        breached = s.breached;
        stabilizers = s.stabilizers;
        coverage = s.coverage;
        for (int i = 0; i < 6; i++) {
            feeds[i] = new StfrFuelFeed();
            Capsule c = s.capsules.get(SIDES[i]);
            if (c == null)
                continue;
            fuels[i] = c.fuel;
            amounts[i] = c.amount;
            locked[i] = c.locked;
            controls[i] = c.input;
        }
        if (frame != null) {
            resumed = true;
            core = frame.core();
            tanks = frame.tanks();
            stabilizers = frame.stabilizers();
            coverage = frame.coverage();
            breached = frame.breach();
            action(frame.settings());
            tanks.loop.target = controls[ControlLayout.FLOW];
            tanks.loop.heating = controls[ControlLayout.HEATER] != 0;
            generated = he;
            long capacity = Math.max(1000000000L, CompositeRegistry.current().settings.onlineEnergyCapacity);
            tanks.energy = Math.max(0, capacity - frame.energyRoom()) + he;
            StfrCorePhysics.passiveCaseCooling(core);
            return;
        }
        core = new StfrCoreSimulation();
        tanks = new SimulationTanks(machine.recipe);
        if (!s.coolant.isEmpty()) {
            var p = StfrCoolingConfig.current().find(s.coolant);
            if (p == null)
                throw new IllegalArgumentException("Unknown coolant " + s.coolant);
            tanks.loop.bind(p);
            tanks.fill(s.cold, s.hot);
        }
        tanks.water = s.water;
        tanks.steam = s.steam;
        for (var e : s.products.entrySet()) {
            if (!tanks.products.components.containsKey(e.getKey()) || e.getValue() < 0
                    || e.getValue() > tanks.productRoom())
                throw new IllegalArgumentException("Invalid product " + e.getKey());
            tanks.ventProduct(e.getKey(), e.getValue());
        }
        int[] settings = {s.suppression, s.offset, s.permeability, s.lasers, s.vent, s.flow, s.heater ? 1 : 0};
        System.arraycopy(settings, 0, controls, ControlLayout.FUEL_SIDES, settings.length);
        core.beginStartup();
        s.core.forEach((id, mu) -> core.composite().set(id, false, mu));
        s.casing.forEach((id, mu) -> core.composite().set(id, true, mu));
        StfrCompositeCore.sync(core);
        core.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL * s.theta;
        core.caseTemperature = s.caseTemperature;
        core.rotation = s.rpm * 1000;
        core.restabilize();
        core.shield = s.shield;
        core.pressure = core.intrinsicPressure();
    }

    // Reuse the trace boundary without integrating an extra tick. Each candidate
    // gets separate inventories and the same independent stream of emergency rolls.
    private ReactorEnvironment(ReactorEnvironment source, byte[] snapshot) throws IOException {
        machine = source.machine;
        scenario = source.scenario;
        event = scenario.events.size(); // No knowledge of scheduled future interventions.
        random = new Random(source.ticks);
        var frame = PhysicsTrace.readFrame(new DataInputStream(new ByteArrayInputStream(snapshot)), machine);
        core = frame.core();
        core.shieldStress = source.core.shieldStress;
        core.rigidityStress = source.core.rigidityStress;
        tanks = frame.tanks();
        tanks.energy = source.tanks.energy;
        tanks.loop.leakRemainder = source.tanks.loop.leakRemainder;
        tanks.loop.drain = source.tanks.loop.drain;
        resumed = source.resumed;
        ticks = source.ticks;
        state = source.state;
        shutdownTicks = source.shutdownTicks;
        peak = source.peak;
        range = source.range;
        warnings = source.warnings;
        coverage = source.coverage;
        stabilizers = source.stabilizers;
        disabledSides = source.disabledSides;
        emptySlots = source.emptySlots;
        breached = source.breached;
        leaking = source.leaking;
        waterIn = source.waterIn;
        steamOut = source.steamOut;
        coldIn = source.coldIn;
        hotOut = source.hotOut;
        productOut = source.productOut;
        energyOut = source.energyOut;
        pumpBudget = source.pumpBudget;
        action(source.controls);
        if (source.protection != null)
            protection = new ProtectiveStop(source.protection);
        for (int i = 0; i < feeds.length; i++) {
            feeds[i] = source.feeds[i].copy();
            locked[i] = source.locked[i];
            fuels[i] = source.fuels[i];
            amounts[i] = source.amounts[i];
        }
    }

    /** Forecast constant targets, ramped by one point per five ticks. */
    public double[][][] forecast(int[][] targets) throws IOException {
        return forecast(targets, false);
    }

    /** Detailed forecasts use the same field order as the training observations. */
    public double[][][] forecast(int[][] targets, boolean detailed) throws IOException {
        int points = detailed ? 2 : 5;
        double[][][] result = new double[targets.length][points][];
        if (targets.length == 0)
            return result;
        var bytes = new ByteArrayOutputStream();
        PhysicsTrace.before(new DataOutputStream(bytes), ticks, core, tanks, tanks.loop, tanks.products, stabilizers,
                coverage, breached, controls, 0);
        byte[] snapshot = bytes.toByteArray();
        for (int i = 0; i < targets.length; i++) {
            // Terminal rows never step. Keep their final observations, including
            // derived fields that are recomputed on the first tick of a live copy.
            var branch = done() ? this : new ReactorEnvironment(this, snapshot);
            validate(targets[i]);
            for (int j = 0; j < points; j++) {
                for (int step = 0; step < 4 && !branch.done(); step++) {
                    if (!branch.stopping()) {
                        for (int k = 0; k < controls.length; k++)
                            branch.controls[k] += Integer.compare(targets[i][k], branch.controls[k]);
                    }
                    branch.step(5);
                }
                if (detailed) {
                    var values = branch.observation().values();
                    double[] point = new double[values.size() + 1];
                    point[0] = branch.done() ? 1 : 0;
                    int index = 1;
                    for (double value : values)
                        point[index++] = value;
                    result[i][j] = point;
                    continue;
                }
                var c = branch.core;
                result[i][j] = new double[]{c.caseTemperature, c.coreTemperature, c.pressure, c.shield, c.shieldStress,
                        branch.generated, branch.done() ? 1 : 0};
            }
        }
        return result;
    }

    public ReactorEnvironment resetScenario(String json) {
        return new ReactorEnvironment(ReactorScenario.parse(new StringReader(json), "training"), machine, 0);
    }

    public boolean done() {
        return state != ONLINE && state != SHUTDOWN;
    }

    public long ticks() {
        return ticks;
    }

    public String status() {
        return state.name();
    }

    private void validate(int[] settings) {
        if (settings.length != controls.length)
            throw new IllegalArgumentException("Expected " + ControlLayout.COUNT + " actions");
        for (int i = 0; i < settings.length; i++) {
            if (settings[i] < (i == ControlLayout.OFFSET ? -100 : 0)
                    || settings[i] > (i == ControlLayout.HEATER ? 1 : 100))
                throw new IllegalArgumentException("Out of range " + ControlLayout.ACTIONS.get(i));
        }
    }

    private boolean stopping() {
        return protection != null && protection.active();
    }

    public String protectionStatus() {
        return protection == null ? "DISABLED NONE -1 -1" : protection.status();
    }

    public void action(int[] settings) {
        if (stopping())
            return;
        validate(settings);
        System.arraycopy(settings, 0, controls, 0, controls.length);
    }

    public void command(String command) {
        String[] a = command.trim().split("\\s+");
        if (a[0].equals("protect") && a.length == 2) {
            if (protection == null)
                protection = new ProtectiveStop();
            protection.locks(Integer.parseInt(a[1]));
            return;
        }
        if (a[0].equals("requestStop") && a.length == 1 && state == ONLINE) {
            if (protection == null)
                protection = new ProtectiveStop();
            protection.request("OPERATOR", ticks);
            return;
        }
        if (a[0].equals("shutdown")) {
            if (state != ONLINE || !StfrEmergencyRules.nominalShutdownAllowed(core.shield, core.shieldStress))
                throw new IllegalArgumentException("Shutdown interlock");
            state = SHUTDOWN;
            return;
        }
        if (a.length < 2)
            throw new IllegalArgumentException("Missing value");
        if (a[0].equals("eject") && a.length == 2) {
            int i = side(a[1]);
            emptySlots |= 1 << i;
            fuels[i] = null;
            amounts[i] = 0;
            locked[i] = false;
            return;
        }
        if (a[0].equals("fuel") && a.length == 4) {
            int i = side(a[1]), n = Integer.parseInt(a[3]);
            checkFuel(a[2], n);
            emptySlots &= ~(1 << i);
            fuels[i] = a[2];
            amounts[i] = n;
            locked[i] = true;
            return;
        }
        if (a[0].equals("input") && a.length == 3) {
            controls[side(a[1])] = checkLevel(Integer.parseInt(a[2]));
            return;
        }
        if (a[0].equals("section") && a.length == 3) {
            int bit = 1 << side(a[1]);
            if (flag(Integer.parseInt(a[2])))
                disabledSides &= ~bit;
            else
                disabledSides |= bit;
            return;
        }
        if (a[0].equals("lock") && a.length == 3) {
            locked[side(a[1])] = flag(Integer.parseInt(a[2]));
            return;
        }
        if (a.length != 2)
            throw new IllegalArgumentException("Invalid command " + command);
        int n = Integer.parseInt(a[1]);
        int index = ControlLayout.ACTIONS.indexOf(a[0]);
        if (index >= 0) {
            int[] settings = controls.clone();
            settings[index] = n;
            action(settings);
            return;
        }
        if (n < 0)
            throw new IllegalArgumentException("Negative quantity");
        switch (a[0]) {
            case "stabilizers" -> {
                if (n > 6)
                    throw new IllegalArgumentException("Maximum 6");
                stabilizers = n;
            }
            case "coverage" -> coverage = checkLevel(n) / 100D;
            case "water" -> tanks.water = Math.min(n, 3600000);
            case "waterIn" -> waterIn = n;
            case "steamOut" -> steamOut = n;
            case "coldIn" -> coldIn = n;
            case "hotOut" -> hotOut = n;
            case "productOut" -> productOut = n;
            case "energyOut" -> energyOut = n;
            case "pumpBudget" -> pumpBudget = n;
            case "leaking" -> leaking = flag(n);
            case "breached" -> breached = flag(n);
            default -> throw new IllegalArgumentException("Unknown command " + a[0]);
        }
    }

    private static boolean flag(int value) {
        if (value != 0 && value != 1)
            throw new IllegalArgumentException("Expected 0 or 1");
        return value == 1;
    }

    public void step(int count) {
        if (count < 0)
            throw new IllegalArgumentException("Negative tick count");
        for (int i = 0; i < count && !done(); i++)
            tick();
    }

    private int working() {
        return Math.min(stabilizers, 6 - Integer.bitCount(disabledSides));
    }

    private boolean refueling() {
        if (emptySlots != 0)
            return true;
        for (int i = 0; i < 6; i++)
            if (fuels[i] != null && (!locked[i] || amounts[i] == 0))
                return true;
        return false;
    }

    private void tick() {
        while (event < scenario.events.size() && scenario.events.get(event).tick == ticks)
            command(scenario.events.get(event++).command);
        if (ticks++ > 0 || resumed)
            tanks.exchange(waterIn, steamOut, coldIn, hotOut, productOut, energyOut);
        tanks.products.tick();
        var loop = tanks.loop;
        loop.target = controls[ControlLayout.FLOW];
        if (loop.profile != null)
            loop.advance(core.caseTemperature, true, controls[ControlLayout.HEATER] != 0, pumpBudget);
        generated = 0;
        int working = working();
        if (state == ONLINE) {
            state = core.caseTemperature >= StfrTurbineOverheat.CASE_THRESHOLD
                    ? TURBINE_OVERHEAT
                    : StfrEmergencyRules.onlineTransition(working, core.shield, core.shieldStress, core.rigidityStress,
                            random.nextDouble());
            if (done())
                return;
            if (protection != null && (resumed || ticks > 1) && protection.tick(this, working, refueling(), breached))
                state = SHUTDOWN;
        }
        if (state == SHUTDOWN) {
            shutdownTicks++;
            if (shutdownTicks == 470) {
                if (working < 6 || refueling() || breached) {
                    state = SHUTDOWN_FAILURE;
                    return;
                }
                core.deactivate();
                for (StfrFuelFeed feed : feeds)
                    feed.clear();
            }
            if (shutdownTicks >= 1140) {
                state = OFFLINE;
                core.coolOffline();
                core.forceOffline();
            }
            if (shutdownTicks > 240)
                return;
        }
        if (leaking && state == ONLINE) {
            int loss = StfrCoolingConfig.current().leakMbPerTick;
            tanks.consumeWater(loss);
            loop.leak(loss);
        }
        boolean direct = machine.directGeneration && state == ONLINE;
        core.setDirectCollectionCoverage(direct ? coverage : 0);
        if (state == ONLINE)
            for (int i = 0; i < 6; i++) {
                if (!locked[i] || controls[i] == 0 || amounts[i] <= 0 || (disabledSides & (1 << i)) != 0)
                    continue;
                final int slot = i;
                feeds[i].tick(core, StfrFuelFeed.demand(controls[i]), fuels[i], () -> {
                    amounts[slot]--;
                    return 1;
                });
            }
        SimulationStep.advance(core, tanks, working, controls, coverage, breached);
        if (direct)
            generated = SimulationStep.generate(core, tanks, coverage);
        if (state == ONLINE && ticks % 20 == 0)
            checkLimits();
        if (!Double.isFinite(core.coreTemperature + core.caseTemperature + core.pressure + core.reactionPower))
            throw new ArithmeticException("Non-finite simulation state at tick " + ticks);
    }

    private void checkLimits() {
        double suppression = Math.max(0, (400 - controls[ControlLayout.SUPPRESSION] * Math.min(4, working())) / 4)
                / 100D;
        var curve = ThermalCurve.compute(core.composite(), CompositeRegistry.current(), core.coreTemperature,
                core.reactionFactor, suppression, Math.min(1, core.shield / 100) * coverage, peak);
        peak = curve.peak();
        range = ThermalCurve.classify(curve.best(), curve.current(), peak, core.coreTemperature, Math.abs(range) == 1);
        long fuel = 0;
        for (int i = 0; i < 6; i++)
            if (locked[i])
                fuel += amounts[i];
        OperatingLimits.evaluate(core, tanks.water, fuel, range, (bit, on, off, id, severity) -> {
            int mask = 1 << bit;
            if (on && (warnings & mask) == 0)
                warnings |= mask;
            else if (off)
                warnings &= ~mask;
        });
    }

    public Map<String, Double> observation() {
        Map<String, Double> row = new LinkedHashMap<>();
        row.put("tick", (double) ticks);
        row.put("state", (double) state.getId());
        row.put("coreTemperature", core.coreTemperature);
        row.put("caseTemperature", core.caseTemperature);
        row.put("pressure", core.pressure);
        row.put("casePressure", core.casePressure);
        row.put("rpm", core.rotation / 1000);
        row.put("shield", core.shield);
        row.put("stress", core.shieldStress);
        row.put("peak", peak);
        row.put("powerU", core.reactionPower);
        row.put("generatedHE", (double) generated);
        row.put("storedHE", (double) tanks.energy);
        row.put("capacitor", core.capacitor);
        row.put("water", (double) tanks.water);
        row.put("steam", (double) tanks.steam);
        row.put("steamProduced", (double) core.steamProduced);
        row.put("cold", (double) tanks.cold);
        row.put("hot", (double) tanks.hot);
        row.put("open", tanks.loop.open);
        row.put("circulation", tanks.loop.circulation);
        row.put("cooling", core.coolingRate);
        row.put("transfer", core.heatTransferRate);
        row.put("products", (double) tanks.products.amount());
        row.put("warnings", (double) warnings);
        row.put("stabilizers", (double) working());
        row.put("disabledSides", (double) disabledSides);
        row.put("refueling", refueling() ? 1D : 0D);
        row.put("productAlarm", (double) ProductInventory.alarmLevel(tanks.products.amount()));
        row.put("blockedSteam", core.steamBlocked ? 1D : 0D);
        row.put("effectiveVent", core.effectiveVent);
        row.put("effectivePermeability", core.effectivePermeability);
        row.put("heaterActive", tanks.loop.heating ? 1D : 0D);
        row.put("pumpPowered", tanks.loop.powered ? 1D : 0D);
        row.put("coverage", coverage);
        row.put("neutronEnergy", core.composite().neutronEnergy);
        for (var s : CompositeRegistry.current().substances.values()) {
            row.put("core." + s.id, core.amount(s.id, false));
            row.put("case." + s.id, core.amount(s.id, true));
            row.put("burn." + s.id, core.composite().consumption.getOrDefault(s.id, 0D));
        }
        for (var reaction : CompositeRegistry.current().reactions)
            row.put("reaction." + reaction.id, core.composite().reactionPower.getOrDefault(reaction.id, 0D));
        for (var e : tanks.products.components.entrySet())
            row.put("product." + e.getKey(), (double) e.getValue().volume.getFill());
        var ids = new ArrayList<>(CompositeRegistry.current().substances.keySet());
        for (int i = 0; i < 6; i++) {
            row.put("amount." + SIDES[i], (double) amounts[i]);
            row.put("fuel." + SIDES[i], (double) ids.indexOf(fuels[i]));
            row.put("locked." + SIDES[i], locked[i] ? 1D : 0D);
            row.put("buffer." + SIDES[i], feeds[i].storedMb());
        }
        for (int i = 0; i < ControlLayout.COUNT; i++)
            row.put("set." + ControlLayout.ACTIONS.get(i), (double) controls[i]);
        return row;
    }
}
