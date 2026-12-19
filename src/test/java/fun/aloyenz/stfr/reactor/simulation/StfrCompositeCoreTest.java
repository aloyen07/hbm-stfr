package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Entry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

final class StfrCompositeCoreTest {

    @Test
    void migratesOldMixturesWithoutChangingExistingInventories() {
        NBTTagCompound old = new NBTTagCompound();
        old.setString("fuel", "DEUTERIUM");
        old.setInteger("matterFormat", 2);
        old.setDouble("coreFuel", 150_000);
        old.setDouble("coreHelium4", 1234.5);
        old.setDouble("caseFuel", 91);
        old.setDouble("coreTemperature", 42_000_000);
        old.setDouble("rotation", 120_000_000);
        old.setDouble("shield", 92);
        old.setBoolean("exists", true);
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.read(old);
        assertEquals(150_000, core.amount(Fuel.DEUTERIUM, false));
        assertEquals(91, core.amount(Fuel.DEUTERIUM, true));
        assertEquals(1234.5, core.coreHelium4());
        assertEquals(42_000_000, core.coreTemperature());
        assertEquals(92, core.shield());
        assertTrue(core.exists());
        core.injectPhysical(Fuel.ANTISCHRABIDIUM, 3);
        NBTTagCompound upgraded = core.write();
        assertEquals(3, upgraded.getInteger("matterFormat"));
        for (int reload = 0; reload < 3; reload++) {
            core.read(upgraded);
            upgraded = core.write();
            assertEquals(150_000, core.amount(Fuel.DEUTERIUM, false));
            assertEquals(3 * StfrCoreSimulation.PLASMA_UNITS_PER_MB, core.amount(Fuel.ANTISCHRABIDIUM, false));
            assertEquals(1234.5, core.coreHelium4());
        }
    }

    @Test
    void keepsTheNamedLegacyMixtureAndFractionalFeedOnReload() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.inject(Fuel.DEUTERIUM, 321);
        core.inject(Fuel.TRITIUM, 123);
        core.caseAmounts[Fuel.HELIUM3.ordinal()] = 12.5;
        core.totals();
        NBTTagCompound old = core.write();
        old.setInteger("matterFormat", 2);
        StfrCoreSimulation restored = new StfrCoreSimulation();
        restored.read(old);
        assertEquals(321, restored.amount(Fuel.DEUTERIUM, false));
        assertEquals(123, restored.amount(Fuel.TRITIUM, false));
        assertEquals(12.5, restored.amount(Fuel.HELIUM3, true));
        for (Fuel fuel : Fuel.values()) {
            if (fuel == Fuel.NONE)
                continue;
            StfrFuelFeed feed = new StfrFuelFeed();
            int[] drained = {0};
            StfrCoreSimulation destination = new StfrCoreSimulation();
            for (int tick = 0; tick < 200; tick++) {
                feed.tick(destination, .24, fuel, () -> {
                    drained[0]++;
                    return 1;
                });
                StfrFuelFeed loaded = new StfrFuelFeed();
                loaded.read(feed.write());
                feed = loaded;
                assertEquals(drained[0],
                        destination.amount(fuel, false) / StfrCoreSimulation.PLASMA_UNITS_PER_MB + feed.storedMb(),
                        1E-9);
            }
        }
    }

    @Test
    void inertComponentsDoNotChangeAnyLegacyPhysics() {
        FluidType oldWater = Fluids.WATER;
        try {
            Fluids.WATER = new FluidType("TEST_COMPOSITE_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            StfrCoreSimulation reference = new StfrCoreSimulation();
            reference.simulateOnline();
            StfrCoreSimulation composite = new StfrCoreSimulation();
            composite.read(reference.write());
            for (Fuel fuel : Fuel.values())
                if (fuel != Fuel.NONE && !fuel.legacy())
                    composite.injectPhysical(fuel, 100);
            StfrPhysicsAcceptanceTest.Storage resourcesA = new StfrPhysicsAcceptanceTest.Storage();
            StfrPhysicsAcceptanceTest.Storage resourcesB = new StfrPhysicsAcceptanceTest.Storage();
            for (int tick = 0; tick < 100; tick++) {
                reference.tick(resourcesA, 6, 40, 70, 40, 35, 15, 35, false, 1, true);
                composite.tick(resourcesB, 6, 40, 70, 40, 35, 15, 35, false, 1, true);
                NBTTagCompound a = reference.write(), b = composite.write();
                a.removeTag("mixture");
                b.removeTag("mixture");
                assertEquals(a, b, "All physical state must remain identical, tick " + tick);
                for (Fuel fuel : Fuel.values())
                    if (fuel != Fuel.NONE && !fuel.legacy())
                        assertEquals(100 * StfrCoreSimulation.PLASMA_UNITS_PER_MB, composite.amount(fuel, false));
            }
        } finally {
            Fluids.WATER = oldWater;
        }
    }

    @Test
    void compositionUsesMuAndSortsAllComponentsBeforePaging() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.inject(Fuel.HYDROGEN, 9);
        core.inject(Fuel.DEUTERIUM, 40);
        core.inject(Fuel.TRITIUM, 5);
        core.inject(Fuel.LITHIUM6, 7);
        core.inject(Fuel.ANTIMATTER, 2);
        List<Entry> entries = StfrCoreComposition.entries(core, 0, 0);
        assertEquals(Fuel.DEUTERIUM, entries.get(0).component.fuel);
        assertEquals(Fuel.ANTIMATTER, entries.get(4).component.fuel);
        assertEquals(2, StfrCoreComposition.pages(entries.size()));
        assertEquals(1, StfrCoreComposition.page(-1, entries.size()));
        assertEquals(0, StfrCoreComposition.page(2, entries.size()));
        assertEquals(1, StfrCoreComposition.pages(0));
        NBTTagCompound snapshot = StfrCoreComposition.snapshot(entries, 1);
        assertEquals(63, snapshot.getDouble("total"));
        assertEquals(1, snapshot.getInteger("page"));
        assertEquals(5, snapshot.getTagList("entries", 10).tagCount());
    }

    @Test
    void pageControlsAreTransmitterCommandsOnly() {
        for (StfrSignal signal : new StfrSignal[]{StfrSignal.CORE_COMPONENTS_NEXT,
                StfrSignal.CORE_COMPONENTS_PREVIOUS}) {
            assertTrue(signal.isCommand());
            assertEquals(StfrSignal.ValueType.COMMAND, signal.valueType());
            assertTrue(signal.availableFor(BlockLogicDevice.Kind.TRANSMITTER));
            assertFalse(signal.availableFor(BlockLogicDevice.Kind.RECEIVER));
        }
    }
}
