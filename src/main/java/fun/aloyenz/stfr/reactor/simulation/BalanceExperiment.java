package fun.aloyenz.stfr.reactor.simulation;

import java.util.ArrayList;
import java.util.List;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;

/** Fixed boundary conditions for independent probes, never mutates the live simulation. */
public final class BalanceExperiment {

    public final long tick;
    public final PhysicsExperiment mixture;
    public final double rpm, pressure, temperature, input, flow, coverage;
    public final int working, water, steam, cold, hot;
    public final long room;
    public final String coolant;
    public final boolean direct, heater;
    private final double opening, capacity;
    private final SimulationTanks tanks;
    private final StfrCoreSimulation probe = new StfrCoreSimulation();
    public final List<String> fluids = new ArrayList<>();
    public final double hePerUnit, efficiency;
    private final long maxPower;
    private final PhysicsExperiment.Energy burn;

    BalanceExperiment(BookSimulation sim, StfrCoreSimulation core, SimulationTanks live, boolean example) {
        var cfg = CompositeRegistry.current().settings;
        tick = example ? -1 : sim.ticks;
        mixture = example ? PhysicsExperiment.example(false) : sim.physicsSnapshot();
        capacity = mixture.capacity();
        burn = mixture.energy(mixture.temperature);
        rpm = example ? 100000 : Math.abs(core.rotation) / 1000;
        pressure = example ? 10000 : core.casePressure;
        temperature = example ? 700 : core.caseTemperature;
        input = example ? 35000 : live.loop.input;
        working = example ? 6 : sim.working();
        flow = example ? .75 : live.loop.circulation;
        opening = example ? 1 : live.loop.open;
        coverage = example ? .85 : sim.supply[8] / 100D;
        water = example || sim.infinite[1] ? 3600000 : (int) Math.min(3600000, sim.supply[2]);
        steam = example || sim.infinite[2] ? 84000000 : (int) Math.min(84000000, sim.supply[3]);
        cold = example ? 300000 : (int) Math.min(300000, sim.supply[4]);
        hot = example ? 300000 : (int) Math.min(300000, sim.supply[5]);
        direct = example || sim.directGeneration;
        heater = example || sim.controls[ControlLayout.HEATER] != 0;
        hePerUnit = cfg.hePerEnergyUnit;
        efficiency = cfg.electricalEfficiency;
        maxPower = cfg.maxGenerationPerTick;
        long cap = Math.max(1000000000L, cfg.onlineEnergyCapacity);
        room = example ? cap : Math.max(0, cap - Math.max(0, live.energy - sim.supply[7]));
        tanks = new SimulationTanks(live.recipe);
        for (var entry : StfrCoolingConfig.catalog())
            fluids.add(entry.fluid());
        fluids.add("OFF");
        coolant = example ? (fluids.contains("LEAD") ? "LEAD" : fluids.get(0)) : sim.coolant;
    }

    public double transfer(double speed, double casePressure) {
        return StfrCorePhysics.transfer(speed, casePressure, mixture.temperature, temperature, capacity, true) / 10000;
    }

    public double gross() {
        return burn.gross();
    }

    public long generation(double fraction) {
        return direct
                ? Math.min(room,
                        StfrElectrodeGeneration.power((burn.core() + burn.casing()) * efficiency, fraction, hePerUnit,
                                maxPower))
                : 0;
    }

    public double netEfficiency(long net) {
        return gross() > 0 ? 100 * net / (gross() * hePerUnit) : Double.NaN;
    }

    public int waterStep() {
        return tanks.recipe.water();
    }

    public int steamStep() {
        return tanks.recipe.steam();
    }

    public int fullSteam() {
        double steps = StfrCoolingConfig.current().primary.maxHeatRemovalPerTick
                / (double) StfrCoolingConfig.current().primary.heatPerMb / waterStep();
        return (int) Math.min(84000000, Math.ceil(steps) * steamStep());
    }

    public record Removal(int water, int steam, int secondary, double primaryHeat, double secondaryHeat) {

        public double total() {
            return primaryHeat + secondaryHeat;
        }
    }

    private void prepare(String fluid, double speed) {
        var loop = tanks.loop;
        loop.profile = StfrCoolingConfig.current().find(fluid);
        loop.open = fluid.equals(coolant) ? opening : 1;
        loop.circulation = speed;
        tanks.fill(cold, StfrCoolingPhysics.CAPACITY - hot);
    }

    // A replenished one-tick trial. Each supply is limited by its sustained port throughput.
    public Removal removal(double temp, String fluid, double speed, int sections, int steamOut) {
        prepare(fluid, speed);
        tanks.water = water;
        tanks.steam = 84000000 - steamOut;
        probe.caseTemperature = temp;
        probe.coolingRate = probe.steamRemainder = 0;
        probe.capacitor = StfrCoreSimulation.MAX_CAPACITOR;
        StfrCorePhysics.cool(probe, tanks, sections, true);
        double primary = (water - tanks.water) * StfrCoolingConfig.current().primary.heatPerMb / 10D;
        return new Removal(water - tanks.water, probe.steamProduced, cold - tanks.cold, primary,
                Math.max(0, probe.coolingRate - primary));
    }

    public long auxiliary(String fluid, double speed, double temp) {
        prepare(fluid, speed);
        if (tanks.loop.profile == null)
            return 0;
        tanks.loop.target = (int) Math.round(speed * 100);
        return tanks.loop.advance(temp, true, heater, Long.MAX_VALUE);
    }

    /** First temperature at which the two circuits meet a constant heat input. */
    public double crossing(double heat, String fluid, double speed) {
        double a = 0, b = 1000;
        if (removal(b, fluid, speed, working, steam).total() < heat)
            return Double.NaN;
        for (int i = 0; i < 24; i++) {
            double mid = (a + b) / 2;
            if (removal(mid, fluid, speed, working, steam).total() >= heat)
                b = mid;
            else
                a = mid;
        }
        return b;
    }
}
