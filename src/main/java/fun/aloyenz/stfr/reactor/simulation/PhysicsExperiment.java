package fun.aloyenz.stfr.reactor.simulation;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeInventory;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.experiment.MixtureProbe;

/** Independent one-tick reaction probes and constant-pressure spin projections. */
public final class PhysicsExperiment {

    private final CompositeInventory inventory;
    private final CompositeCatalog catalog;
    private final double factor, field, extraction;
    public final double temperature, rotation, pressure;
    public final int suppression, offset, stabilizers;
    public final long tick;

    PhysicsExperiment(StfrCoreSimulation core, int suppression, int offset, int working, double coverage,
            boolean direct, long tick) {
        inventory = core.composite().copy();
        catalog = CompositeRegistry.current();
        factor = core.reactionFactor;
        field = Math.min(1, Math.max(0, core.shield / 100)) * coverage;
        extraction = direct ? catalog.settings.electricalEfficiency * coverage : 0;
        temperature = core.coreTemperature;
        pressure = core.casePressure;
        rotation = core.rotation;
        this.tick = tick;
        this.suppression = suppression;
        this.offset = offset;
        stabilizers = Math.min(4, working);
    }

    public static PhysicsExperiment example(boolean tritium) {
        var core = new StfrCoreSimulation();
        core.composite().set("deuterium", false, tritium ? 75000 : 150000);
        if (tritium)
            core.composite().set("tritium", false, 75000);
        core.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL * (tritium ? .6 : 1);
        core.casePressure = 10000;
        return new PhysicsExperiment(core, 50, 70, 6, 1, true, -1);
    }

    public record Energy(double gross, double core, double casing, double neutrons, double escape) {

    }
    public Energy energy(double temp) {
        var result = CompositeReactionEngine.tick(inventory.copy(), catalog, temp, factor,
                StfrCompositeCore.suppressionFactor(suppression, stabilizers), field, extraction);
        return new Energy(result.releasedEnergy, result.coreHeat, result.caseHeat, result.neutronGenerated,
                result.escapedEnergy);
    }

    double capacity() {
        return Math.max(1, CompositeReactionEngine.heatCapacity(inventory, catalog));
    }

    public MixtureProbe mixtures() {
        return new MixtureProbe(inventory, catalog, factor,
                StfrCompositeCore.suppressionFactor(suppression, stabilizers), field, extraction);
    }

    public boolean empty() {
        return inventory.total(false) == 0;
    }

    public double amount(String id) {
        return inventory.amount(id, false);
    }
    public record Burn(double rate, double deuterium, double tritium, double energy, double heat, double control) {

    }
    public Burn burn(double temp, int setting) {
        var mix = inventory.copy();
        double control = StfrCompositeCore.suppressionFactor(setting, stabilizers);
        var result = CompositeReactionEngine.tick(mix, catalog, temp, factor, control, field, extraction);
        return new Burn(result.reacted, mix.consumption.getOrDefault("deuterium", 0D),
                mix.consumption.getOrDefault("tritium", 0D), result.releasedEnergy, result.coreHeat, control);
    }

    public static double change(double rotation, double pressure, int offset, int working) {
        return StfrCorePhysics.spinChange(rotation, pressure, offset, Math.min(4, Math.max(0, working)));
    }

    /** A finite projection also covers reversals and the low-speed branches of the drag law. */
    public double project(int ticks, int drive, int working, double casePressure) {
        double r = rotation;
        for (int i = 0; i < ticks; i++)
            r += change(r, casePressure, drive, working);
        return r / 1000;
    }
}
