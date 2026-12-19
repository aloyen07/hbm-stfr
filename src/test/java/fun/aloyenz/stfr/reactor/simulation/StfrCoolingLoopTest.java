package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.StringReader;

import com.google.gson.Gson;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Heatable;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.monitor.StfrMonitorText;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

class StfrCoolingLoopTest {

    private static FluidType type(String id) {
        return new FluidType("TEST_LOOP_" + id, 0, 0, 0, 0, EnumSymbol.NONE);
    }

    private final StfrCoolingConfig cfg = StfrCoolingConfig.defaults();
    private static class Storage implements StfrCoolingLoop.Tanks {

        int cold, hot;
        public void reset(StfrCoolingConfig.Profile p) {
            fill(0, 0);
        }

        public int cold() {
            return cold;
        }

        public int hot() {
            return hot;
        }

        public void fill(int cold, int hot) {
            this.cold = cold;
            this.hot = hot;
        }
    }
    private final Storage storage = new Storage();
    private final StfrCoolingLoop loop = new StfrCoolingLoop(storage);

    private StfrCoolingConfig.Profile fill(String id, int amount) {
        var p = cfg.find(id);
        p.bind(type(id).setTemp(id.equals("SODIUM") ? 400 : id.equals("LEAD") ? 350 : 20), type(id + "_HOT"));
        loop.bind(p);
        storage.cold = amount;
        return p;
    }

    @Test
    void loopsWorkIndependentlyWhenEitherOutletFills() {
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try {
            Fluids.WATER = type("PARALLEL_WATER");
            Fluids.STEAM = type("PARALLEL_STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            var profile = fill("SODIUM", 100000);
            for (int i = 0; i < profile.circulationTicks; i++)
                loop.advance(1200, true, false, 100000);
            class Both implements StfrThermalResources {

                int water = 1000000, room = 1000000;
                public int waterAmount() {
                    return water;
                }

                public int steamRoom() {
                    return room;
                }

                public int productRoom() {
                    return 0;
                }

                public void consumeWater(int amount) {
                    water -= amount;
                }

                public int produceSteam(int amount) {
                    room -= amount;
                    return amount;
                }

                public int produceHelium(int amount) {
                    return 0;
                }

                public double coolSecondary(double temperature, double fraction) {
                    return loop.removeHeat(temperature, fraction);
                }
            }
            for (int mask = 0; mask < 4; mask++) {
                var tanks = new Both();
                if ((mask & 1) != 0)
                    tanks.room = 0;
                storage.hot = (mask & 2) != 0 ? StfrCoolingLoop.CAPACITY : 0;
                int before = storage.cold;
                var core = new StfrCoreSimulation();
                core.coreExists = true;
                core.caseTemperature = 1200;
                core.tick(tanks, 6, 0, 100, 0, 0, 0, 0);
                assertEquals((mask & 1) == 0, tanks.water < 1000000);
                assertEquals((mask & 2) == 0, storage.cold < before);
                double heat = (1000000 - tanks.water) * cfg.primary.heatPerMb
                        + (before - storage.cold) * profile.heatPerMb;
                assertEquals(heat, core.coolingRate() * 10, 1E-6);
                assertEquals(1200 - heat / 100000, core.caseTemperature(), 1E-8);
            }
        } finally {
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    @Test
    void waterLimitedEvenWithUnlimitedSupplyAndFreeSteamOutput() {
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try {
            Fluids.WATER = type("WATER");
            Fluids.STEAM = type("STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            for (int count : new int[]{0, 3, 5, 6}) {
                var core = new StfrCoreSimulation();
                core.coreExists = true;
                core.caseTemperature = 4900;
                var tanks = new StfrPhysicsAcceptanceTest.Storage();
                tanks.water = 1_000_000;
                core.tick(tanks, count, 0, 100, 0, 0, 0, 0);
                int limit = cfg.primary.maxHeatRemovalPerTick * count / 6 / cfg.primary.heatPerMb;
                assertEquals(limit, 1_000_000 - tanks.water);
                assertEquals(limit * 100, tanks.steam);
                assertEquals(limit * cfg.primary.heatPerMb / 10D, core.coolingRate(), 1E-7);
            }
        } finally {
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    @Test
    void compositeDeuteriumRunsOnWaterAlone() {
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try {
            Fluids.WATER = type("DD_WATER");
            Fluids.STEAM = type("DD_STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            var core = new StfrCoreSimulation();
            core.beginStartup();
            core.inject("deuterium", 150000);
            core.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL;
            core.caseTemperature = 300;
            core.rotation = 120_000_000;
            core.ignite();
            var tanks = new StfrPhysicsAcceptanceTest.Storage();
            double released = 0;
            for (int t = 0; t < 1200; t++) {
                tanks.water = 1000000;
                tanks.steam = 0;
                core.tick(tanks, 6, 40, 95, 60, 15, 10, 15);
                released += core.reactionPower();
                assertTrue(core.caseTemperature() < 950);
            }
            assertTrue(core.exists());
            assertTrue(released > 0);
        } finally {
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    @Test
    void limitsAndHeatConservationForAllFourCoolants() {
        for (var p : cfg.secondary) {
            fill(p.fluid, 100000);
            for (int i = 0; i < p.circulationTicks; i++)
                loop.advance(1000, true, false, 100000);
            assertEquals(100, loop.flow());
            assertEquals(0, loop.removeHeat(p.binding.cold.temperature, 1));
            double heat = loop.removeHeat(1000, 1);
            assertEquals(p.maxHeatRemovalPerTick / p.heatPerMb * p.heatPerMb, heat);
            assertEquals(heat, loop.hotAmount() * p.heatPerMb);
            assertEquals(100000, loop.coldAmount() + loop.hotAmount());
            storage.hot = StfrCoolingLoop.CAPACITY;
            assertEquals(0, loop.removeHeat(4000, 1));
        }
    }

    @Test
    void frozenPipeNeedsPoweredThawAndDrainOnlyDeliversHotFluid() {
        var p = fill("LEAD", 100);
        for (int t = 0; t < p.freezeTicks; t++)
            loop.advance(20, false, false, 0);
        assertEquals(0, loop.passability());
        loop.advance(500, true, false, 100000);
        assertEquals(0, loop.passability());
        loop.holdDrain(1);
        assertFalse(loop.accepts());
        assertEquals(0, loop.advance(20, false, true, 0));
        assertEquals(100, loop.coldAmount());
        for (int i = 0; i < p.thawTicks; i++)
            assertEquals(cfg.heaterHePerTick, loop.advance(20, false, true, cfg.heaterHePerTick));
        assertEquals(100, loop.passability());
        long cost = 0;
        for (int i = 0; i < 100 && loop.coldAmount() > 0; i++)
            cost += loop.advance(20, false, true, cfg.heaterHePerTick) - cfg.holdHePerTick;
        assertEquals(100L * p.heatPerMb * cfg.drainHePerHeat, cost);
        assertEquals(0, loop.coldAmount());
        assertEquals(100, loop.hotAmount());
        assertEquals("occupied", loop.select(p.binding.cold, true));
        assertEquals("offline", loop.select(p.binding.cold, false));
    }

    @Test
    void partialFreezeScalesLeakAndSurvivesReload() {
        var p = fill("SODIUM", 12000);
        for (int t = 0; t < p.freezeTicks / 2; t++)
            loop.advance(20, false, false, 0);
        loop.adjust(-27);
        var loaded = new StfrCoolingLoop(new Storage());
        loaded.read(loop.write(), cfg);
        assertEquals(73, loaded.target());
        assertEquals(50, loaded.passability(), 1);
        loaded.leak(100);
        assertEquals(11950, loaded.coldAmount(), 1);
        for (int t = 0; t < p.freezeTicks; t++)
            loaded.advance(20, false, false, 0);
        int before = loaded.coldAmount();
        loaded.leak(100);
        assertEquals(before, loaded.coldAmount());
        var removed = new StfrCoolingLoop(new Storage());
        removed.read(loaded.write(), StfrCoolingConfig.defaults());
        assertEquals("config", removed.warning());
        assertEquals(loaded.write(), removed.write());
    }

    @Test
    void nonlinearPumpAndNoFreeCoolingAfterPowerLoss() {
        var p = fill("SODIUM", 10000);
        loop.adjust(-50);
        for (int t = 0; t < p.circulationTicks; t++)
            loop.advance(600, true, false, 100000);
        assertEquals(p.pumpHePerTick / 4, loop.advance(600, true, false, 100000));
        assertEquals(0, loop.advance(600, true, false, 0));
        assertEquals(0, loop.removeHeat(950, 1));
        assertEquals("power", loop.warning());
    }

    @Test
    void graphShowsLastSixtySamplesInOrderAndSignedBalance() {
        for (int i = 0; i < 75; i++) {
            loop.measure(.01, i);
            loop.sample();
        }
        NBTTagCompound n = new NBTTagCompound();
        loop.snapshot(n);
        assertEquals(115, n.getIntArray("heatHistory")[0]);
        assertEquals(74, n.getIntArray("heatHistory")[119]);
        assertEquals(100, loop.balance());
        loop.measure(-.005, 60);
        assertEquals(-50, loop.balance());
        assertEquals(10, loop.input());
    }

    @Test
    void resolvesHbmRecipeAndRequiresEmptyOfflineCircuitForIdentifier() {
        Bootstrap.register();
        var p = cfg.secondary[0];
        cfg.secondary = new StfrCoolingConfig.Profile[]{p};
        FluidType cold = type("CUSTOM_COLD"), hot = type("CUSTOM_HOT");
        var texture = new ResourceLocation("minecraft", "blocks/water_still");
        for (FluidType f : new FluidType[]{cold, hot})
            FluidRegistry.registerFluid(new Fluid(f.getFFName(), texture, texture));
        cold.addTraits(new FT_Heatable().addStep(300, 1, hot, 1));
        p.fluid = cold.getName();
        cfg.resolve();
        assertEquals("unsupported", loop.select(hot, true, cfg));
        assertEquals("offline", loop.select(cold, false, cfg));
        assertEquals("selected", loop.select(cold, true, cfg));
        assertTrue(loop.accepts());
        storage.cold = 1;
        assertEquals("occupied", loop.select(cold, true, cfg));
        assertSame(hot, p.binding.hot);
    }

    @Test
    void thermalTransferIncreasesAboveNominalAndWaterStopsAtTheSameCap() {
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try {
            Fluids.WATER = type("HOT_WATER");
            Fluids.STEAM = type("HOT_STEAM");
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 1, Fluids.STEAM, 100));
            double nominal = 0;
            for (int multiplier : new int[]{1, 2}) {
                var core = new StfrCoreSimulation();
                core.beginStartup();
                core.inject("deuterium", 150000);
                core.coreTemperature = StfrCoreSimulation.CORE_TEMP_NOMINAL * multiplier;
                core.caseTemperature = 2000;
                core.ignite();
                var tanks = new StfrPhysicsAcceptanceTest.Storage();
                tanks.water = 1000000;
                core.tick(tanks, 6, 0, 100, 0, 0, 0, 0);
                assertEquals(cfg.primary.maxHeatRemovalPerTick / cfg.primary.heatPerMb, 1000000 - tanks.water);
                if (multiplier == 1)
                    nominal = core.heatTransferRate();
                else
                    assertEquals(2 * nominal, core.heatTransferRate(), 1E-5);
            }
            assertTrue(nominal > 0);
        } finally {
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    @Test
    void configurationAndSignalBoundaries() {
        cfg.secondary[0].freezeTicks = 0;
        assertThrows(IllegalArgumentException.class,
                () -> StfrCoolingConfig.parse(new StringReader(new Gson().toJson(cfg))));
        for (var signal : StfrSignal.coolingOutputs()) {
            if (signal == StfrSignal.NONE)
                continue;
            assertTrue(signal.availableFor(BlockLogicDevice.Kind.RECEIVER));
            assertFalse(signal.availableFor(BlockLogicDevice.Kind.TRANSMITTER));
        }
        assertTrue(StfrMonitorText.valid("Heat $SHEAT Dr $SDRAIN"));
        assertTrue(StfrMonitorText.valid("Flow $SFLOW/$SSET"));
    }
}
