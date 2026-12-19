package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeConfig;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

class StfrPhysicsMigrationTest {

    @Test
    void serverReloadDoesNotUpgradeAnOldRunningCoreButAFullStartupDoes() {
        StfrCoreSimulation old = new StfrCoreSimulation();
        old.simulateOnline();
        NBTTagCompound save = old.write();
        save.removeTag("physicsVersion");
        save.removeTag("compositeInventory");
        StfrCoreSimulation loaded = new StfrCoreSimulation();
        loaded.read(save);
        assertFalse(loaded.compositePhysics());
        assertTrue(loaded.needsPhysicsRestart());
        assertEquals(150_000, loaded.amount(Fuel.DEUTERIUM, false));
        loaded.read(loaded.write());
        assertFalse(loaded.compositePhysics());
        loaded.forceOffline();
        loaded.ignite();
        assertFalse(loaded.compositePhysics(), "Emergency recovery is not a full restart");
        loaded.deactivate();
        loaded.beginStartup();
        assertTrue(loaded.compositePhysics());
        assertFalse(loaded.needsPhysicsRestart());
        loaded.inject("water", 123);
        StfrCoreSimulation restored = new StfrCoreSimulation();
        restored.read(loaded.write());
        assertTrue(restored.compositePhysics());
        assertEquals(123, restored.amount("water", false));
        assertEquals(0, restored.amount(Fuel.DEUTERIUM, false));
    }

    @Test
    void migrationTransfersFractionalKnownAndCustomContentsExactlyOnce() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.inject(Fuel.DEUTERIUM, 1.25);
        core.inject(Fuel.ANTIMATTER, .75);
        core.inject("custom_substance", .123);
        core.coreHelium4 = 3.5;
        core.caseHelium4 = 4.25;
        core.beginStartup();
        for (int reload = 0; reload < 4; reload++) {
            core.read(core.write());
            assertEquals(1.25, core.amount("deuterium", false));
            assertEquals(.75, core.amount("antimatter", false));
            assertEquals(.123, core.amount("custom_substance", false));
            assertEquals(3.5, core.coreHelium4());
            assertEquals(4.25, core.caseHelium4());
        }
    }

    @Test
    void catalogUpdatesApplyToAllCompositeCoresWithoutRestartingLegacyPhysics() {
        CompositeCatalog saved = CompositeRegistry.current();
        try {
            StfrCoreSimulation a = new StfrCoreSimulation(), b = new StfrCoreSimulation(),
                    legacy = new StfrCoreSimulation();
            a.beginStartup();
            b.beginStartup();
            a.inject("deuterium", 100);
            b.inject("deuterium", 100);
            legacy.inject(Fuel.DEUTERIUM, 100);
            assertEquals(1000, a.intrinsicPressure());
            assertEquals(1000, b.intrinsicPressure());
            CompositeCatalog next = CompositeConfig.load(Files.createTempDirectory("stfr-live-catalog"));
            next.substances.get("deuterium").pressureWeight = 3;
            CompositeRegistry.install(next);
            assertEquals(3000, a.intrinsicPressure());
            assertEquals(3000, b.intrinsicPressure());
            assertEquals(1000, legacy.intrinsicPressure());
            assertTrue(a.compositePhysics());
            assertTrue(b.compositePhysics());
        } catch (IOException error) {
            throw new AssertionError(error);
        } finally {
            CompositeRegistry.install(saved);
        }
    }

    @Test
    void annihilationDoesNotWaitForPlasmaIgnition() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        core.inject("deuterium", 1);
        core.inject("antimatter", 2);
        core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 0, 0, false, 1);
        assertFalse(core.exists());
        assertEquals(0, core.amount("deuterium", false), 1E-8);
        assertEquals(0, core.amount("antimatter", false), 1E-8);
        assertEquals(0, core.coreTemperature());
        assertEquals(20 + 3726 * .8 * .00001, core.caseTemperature(), 1E-9);
    }

    @Test
    void almostCompleteAnnihilationDoesNotConcentrateHeatInTheRemainder() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        core.inject("deuterium", 1000);
        core.inject("antimatter", 1998);
        double temperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
        core.eventTemperature(temperature);
        double capacity = CompositeReactionEngine.heatCapacity(core.composite(), CompositeRegistry.current());
        core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 0, 0, false, 1);

        assertEquals(1, core.amount("deuterium", false), 1E-9);
        assertEquals(temperature + 999 * 3726 * .15 * 10_000 / capacity, core.coreTemperature(), 1E-6);
        double retained = 1D / 2998;
        double routedHeat = temperature * capacity / 10_000 * (1 - retained)
                + 999 * 3726 * (.65 + .15 * (1 - retained));
        assertEquals(20 + routedHeat * .00001, core.caseTemperature(), 1E-8);
    }

    @Test
    void annihilatingTheLastPlasmaExtinguishesAnIgnitedCore() {
        FluidType oldWater = Fluids.WATER;
        try {
            Fluids.WATER = new FluidType("TEST_ANNIHILATION_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            StfrCoreSimulation core = new StfrCoreSimulation();
            core.beginStartup();
            core.ignite();
            core.eventTemperature(StfrCoreSimulation.CORE_TEMP_NOMINAL);
            core.inject("deuterium", 1000.5);
            core.inject("antimatter", 2000);
            core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 100, 0, false, 1);
            assertFalse(core.exists());
            assertEquals(0, core.amount("deuterium", false));
            assertEquals(0, core.coreTemperature());
            assertEquals(100, core.capacitor());
        } finally {
            Fluids.WATER = oldWater;
        }
    }

    @Test
    void traceAmountsDisappearOnlyFromTheCoreAndOneUnitIsKept() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        core.inject("deuterium", 1);
        core.inject("antimatter", .99);
        core.inject("neutron", .5);
        core.composite().neutronEnergy = 10;
        core.composite().set("antimatter", true, .99);
        core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 0, 0, false, 1);
        assertEquals(1, core.amount("deuterium", false));
        assertEquals(0, core.amount("antimatter", false));
        assertEquals(0, core.amount("neutron", false));
        assertEquals(0, core.composite().neutronEnergy);
        assertEquals(.99, core.amount("antimatter", true));
        assertEquals(20, core.caseTemperature());
    }

    @Test
    void highCasePressureBrakesEitherRotorDirectionOnlyToZero() {
        FluidType oldWater = Fluids.WATER;
        try {
            Fluids.WATER = new FluidType("TEST_ROTOR_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            for (int direction : new int[]{-1, 1}) {
                StfrCoreSimulation core = new StfrCoreSimulation();
                core.simulateOnline();
                core.rotation = direction * 3_000_000;
                core.caseAmounts[Fuel.DEUTERIUM.ordinal()] = 1E10;
                core.totals();
                core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 0, 0, false, 1);
                assertEquals(0, core.rotation());
            }
        } finally {
            Fluids.WATER = oldWater;
        }
    }

}
