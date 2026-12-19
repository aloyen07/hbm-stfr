package fun.aloyenz.stfr.reactor;

import java.util.Arrays;
import java.util.EnumSet;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import org.apache.logging.log4j.LogManager;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.item.fuel.ItemFuelCapsule;
import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.autopilot.StfrAutopilot;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;
import fun.aloyenz.stfr.reactor.effects.StfrOperatingEffects;
import fun.aloyenz.stfr.reactor.failure.StfrAnnihilationEffects;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.reactor.simulation.StfrCompositeCore;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;
import fun.aloyenz.stfr.reactor.structure.StfrReactorChecks;
import fun.aloyenz.stfr.reactor.structure.StfrReactorPorts;
import fun.aloyenz.stfr.reactor.structure.StfrStructureValidator;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

final class StfrReactorSimulation {

    private StfrReactorSimulation() {
    }

    static StfrCoreSimulation.Fuel fuelOf(FluidStack fluid) {
        return fluid == null || fluid.amount <= 0
                ? StfrCoreSimulation.Fuel.NONE
                : StfrCapsuleFluids.legacyFuel(fluid.getFluid());
    }

    static void tickSimulation(StfrReactor r, World world) {
        if (r.runState == RunState.ONLINE && r.coolantIntakeLeaking) {
            int loss = StfrCoolingConfig.leakRate();
            r.resources.consumeWater(loss);
            r.resources.cooling().leak(loss);
        }
        boolean ordinary = r.runState == RunState.ONLINE || r.runState == RunState.REIGNITION && r.stateTicks >= 380;
        boolean direct = ordinary && StfrConfig.directGeneration && r.destabilizerStage != 5;
        double coverage = StfrReactorStatus.electrodeCoverage(r, world);
        double poison = Math.exp(-.288D * r.poloniumMb() / 96D);
        r.core.setDirectCollectionCoverage(direct ? coverage : 0);
        r.core.setDigammaPhysics(r.digammaActive, poison);
        r.core.setShieldOverdrive(r.destabilizerStage >= 1 && r.destabilizerStage <= 5);
        boolean injecting = ordinary || r.runState == RunState.STARTUP_CONFIRMED && r.stateTicks >= 860;
        if (injecting && r.core.compositePhysics())
            StfrReactorSimulation.injectFuel(r, world);
        double caseBefore = r.core.caseTemperature();
        int stabilizers = r.workingStabilizers();
        boolean breach = !r.caseIntact(world);
        if (r.recording != null)
            r.recording.begin(r, world.getTotalWorldTime(), stabilizers, coverage, breach);
        r.core.tick(r.resources, stabilizers, r.fuelInputLevel(), r.suppression, r.offset, r.permeability, r.lasers,
                r.vent, !r.catastrophic() || ordinary, coverage, breach);
        StfrAnnihilationEffects.tick(r, world);
        if (injecting && !r.core.compositePhysics())
            StfrReactorSimulation.injectFuel(r, world);
        // Record the integration boundary before terrain effects (e.g. boiling a water block).
        double integratedTemperature = r.core.caseTemperature();
        StfrOperatingEffects.tick(world, r);
        if (r.runState == RunState.STARTUP_FAILURE && r.stateTicks >= 783 && !r.failure.recovering())
            r.core.failureHeat();
        r.resources.cooling().measure(r.core.caseTemperature() - caseBefore, r.core.coolingRate());
        r.temperature = r.core.caseTemperature();
        r.pressure = r.core.pressure();
        if (direct) {
            long raw = StfrElectrodeGeneration.power(r.core.electricalPower(), coverage,
                    r.core.compositePhysics()
                            ? CompositeRegistry.current().settings.hePerEnergyUnit
                            : StfrConfig.directHePerMw,
                    r.core.compositePhysics()
                            ? CompositeRegistry.current().settings.maxGenerationPerTick
                            : StfrConfig.maxOnlineGenerationPerTick);
            r.generatedPower = r.resources.addEnergy((long) (raw * (r.digammaActive ? 1.8D : 1D)));
            r.resources.beginOutputTick((long) ((r.core.compositePhysics()
                    ? CompositeRegistry.current().settings.maxGenerationPerTick
                    : StfrConfig.maxOnlineGenerationPerTick) * (r.digammaActive ? 1.8D : 1D)));
        } else {
            r.generatedPower = 0;
            r.resources.beginOutputTick(0);
        }
        if (r.recording != null)
            r.recording.finish(r, integratedTemperature);
        StfrAnnouncementController.tickOperatingAlarms(r, world);
        if (r.runState == RunState.ONLINE && world.getTotalWorldTime() % 20 == 0)
            StfrAnnouncementController.checkOperatingWarnings(r, world);
        if (r.core.shield() <= 0 || r.core.pressure() >= 5_000_000 || r.core.caseTemperature() >= 1010)
            StfrReactorSimulation.logCritical(r, "CORE_LIMIT", world);
        else
            r.criticalLogged = false;
        StfrDigammaController.tickDigammaChemistry(r, world);
        StfrDigammaController.tickDigammaSettling(r);
    }

    static void injectFuel(StfrReactor r, World world) {
        var pilot = StfrAutopilot.feedController(r);
        EnumSet<EnumFacing> fed = EnumSet.noneOf(EnumFacing.class);
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (!StfrReactorChecks.fuelSlotCell(r, world, cell, analyzer))
                continue;
            EnumFacing side = StfrRadialSymmetry.sourceDirection(cell.localPos);
            if (side == null || !r.turbineWorks(side) || (pilot == null && r.fuelInputLevel(side) <= 0))
                continue;
            TileEntity tile = world.getTileEntity(origin.add(cell.localPos));
            if (!(tile instanceof TileEntityFuelSlot))
                continue;
            TileEntityFuelSlot slot = (TileEntityFuelSlot) tile;
            FluidStack fluid = ItemFuelCapsule.getFluid(slot.getCapsule());
            String incoming = fluid == null
                    ? null
                    : r.core.compositePhysics()
                            ? CompositeRegistry.substance(fluid.getFluid())
                            : fuelOf(fluid) == StfrCoreSimulation.Fuel.NONE
                                    ? null
                                    : StfrCompositeCore.id(fuelOf(fluid));
            boolean ready = slot.isLocked() && slot.getPhase() == TileEntityFuelSlot.READY;
            if ((!ready && pilot == null) || !fed.add(side))
                continue;
            if (pilot != null) {
                int i = side.getIndex();
                r.pilotFuels[i] = ready ? incoming : null;
                r.pilotAmounts[i] = ready && fluid != null ? fluid.amount : 0;
                int current = r.fuelInputLevel(side);
                int allowed = pilot.allow(i, r.pilotFuels[i], current);
                if (allowed != current)
                    r.fuelInputs.adjust(side, allowed - current);
                if (allowed == 0)
                    continue;
            }
            if (!ready)
                continue;
            r.fuelFeeds[side.getIndex()].tick(r.core, StfrFuelFeed.demand(r.fuelInputLevel(side)), incoming,
                    () -> slot.drainFuel(1));
        }
    }

    static void logCritical(StfrReactor r, String reason, World world) {
        if (r.criticalLogged)
            return;
        r.criticalLogged = true;
        LogManager.getLogger("HBM-STFR").error(
                "STFR critical condition {} at {} in dimension {} (shield={}, pressure={}," + " case={}C)", reason,
                r.center, world.provider.getDimension(), r.core.shield(), r.core.pressure(), r.core.caseTemperature());
    }

    static void refreshTelemetry(StfrReactor r, World world) {
        Arrays.fill(r.injectionList, 0);
        Arrays.fill(r.pilotFuels, null);
        Arrays.fill(r.pilotAmounts, 0);
        r.fuelRemaining = 0;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (!StfrReactorChecks.fuelSlotCell(r, world, cell, analyzer))
                continue;
            EnumFacing direction = StfrRadialSymmetry.sourceDirection(cell.localPos);
            TileEntity tile = world.getTileEntity(origin.add(cell.localPos));
            if (!(tile instanceof TileEntityFuelSlot))
                continue;
            TileEntityFuelSlot slot = (TileEntityFuelSlot) tile;
            FluidStack fluid = ItemFuelCapsule.getFluid(slot.getCapsule());
            if (!r.hasSupportedFuel(fluid) || slot.getPhase() != TileEntityFuelSlot.READY || !slot.isLocked())
                continue;
            r.fuelRemaining += fluid.amount;
            if (r.turbineWorks(direction)) {
                r.pilotFuels[direction.getIndex()] = CompositeRegistry.substance(fluid.getFluid());
                r.pilotAmounts[direction.getIndex()] = fluid.amount;
            }
            r.injectionList[direction.getIndex()] = Math.max(0, r.fuelInputLevel(direction) * 100);
        }
        // Migrate legacy port contents before reading the common tanks.
        for (EnumFacing direction : EnumFacing.VALUES)
            for (TileEntityMultiFluidPort port : StfrReactorPorts.portsForDirection(r, world, direction))
                if (r.portOperational(port.getPos()))
                    port.getAllTanks();
        r.waterAmount = r.resources.water().getFill();
        r.steamAmount = r.resources.steam().getFill();
        r.lubricantAmount = r.resources.lubricant().getFill();
        r.productsAmount = r.resources.products().amount();
        r.energyAmount = r.resources.energy();
    }
}
