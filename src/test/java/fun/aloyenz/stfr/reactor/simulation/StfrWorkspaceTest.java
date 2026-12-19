package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.nio.file.*;

import com.hbm.inventory.fluid.*;
import com.hbm.inventory.fluid.trait.FT_Heatable;
import com.hbm.render.misc.EnumSymbol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.StfrElectrodeGeneration;
import fun.aloyenz.stfr.reactor.cooling.HbmSteamRecipe;
import fun.aloyenz.stfr.reactor.cooling.SteamRecipe;

class StfrWorkspaceTest {

    @TempDir
    Path directory;

    @Test
    void gameRecipeAndRecordingReplayIndependentlyAndDetectDivergence() throws Exception {
        var original = StfrCoolingConfig.current();
        var catalog = CompositeRegistry.current();
        boolean direct = StfrConfig.directGeneration;
        FluidType water = Fluids.WATER, steam = Fluids.STEAM;
        try {
            StfrConfig.directGeneration = true;
            Fluids.WATER = new FluidType("TRACE_WATER", 0, 0, 0, 0, EnumSymbol.NONE);
            Fluids.STEAM = new FluidType("TRACE_STEAM", 0, 0, 0, 0, EnumSymbol.NONE);
            Fluids.WATER.addTraits(new FT_Heatable().addStep(200, 2, Fluids.STEAM, 75));
            var profile = MachineProfile.load(null);
            StfrCoolingConfig.current().find("LEAD").inlet = 361;
            MachineProfile.export(directory);
            var env = new ReactorEnvironment(ReactorScenario.load("exotic_mixed"), profile, 0);
            env.step(30);
            var game = new StfrCoolingLoop(env.tanks);
            game.bind(StfrCoolingConfig.current().find("LEAD"));
            env.tanks.fill(50000, 5000);
            var file = directory.resolve("physics.bin");
            try (var out = new DataOutputStream(Files.newOutputStream(file))) {
                PhysicsTrace.header(out, 10);
                for (int i = 0; i < 10; i++) {
                    game.advance(env.core.caseTemperature, true, false, 1000000);
                    env.core.setDirectCollectionCoverage(.8);
                    env.tanks.water = 100000;
                    var store = new SimulationTanks(HbmSteamRecipe.resolve()) {

                        @Override
                        public double coolSecondary(double t, double f) {
                            return game.removeHeat(t, f);
                        }
                    };
                    store.water = 100000;
                    store.products.vent("TRITIUM", 123.75);
                    PhysicsTrace.before(out, 200 + i, env.core, store, game, store.products, 5, .8, false, env.controls,
                            200);
                    env.core.tick(store, 5, 0, 50, 60, 28, 0, 100, true, .8, false);
                    long he = Math.min(200, StfrElectrodeGeneration.power(env.core.electricalPower(), .8,
                            catalog.settings.hePerEnergyUnit, catalog.settings.maxGenerationPerTick));
                    PhysicsTrace.after(out, PhysicsTrace.result(env.core, store, game, store.products, he));
                }
            }
            profile = MachineProfile.load(directory);
            assertEquals(361, StfrCoolingConfig.current().find("LEAD").inlet);
            assertEquals(10, PhysicsTrace.replay(file, profile));
            var episodes = new PhysicsTrace.Episodes(file, profile);
            var scenario = ReactorScenario.load("exotic_mixed");
            var last = episodes.start(scenario, 9, 123, 0);
            assertEquals(0, last.ticks());
            assertEquals(env.core.coreTemperature, last.core.coreTemperature, 1e-8);
            assertEquals(200, last.generated);
            assertEquals(.8, last.coverage);
            assertEquals(5, last.stabilizers);
            assertArrayEquals(env.controls, last.controls);
            assertThrows(IllegalArgumentException.class, () -> episodes.start(scenario, 10, 123, 0));
            assertThrows(IllegalArgumentException.class, () -> episodes.start(scenario, 0, 123, 51));
            var a = episodes.start(scenario, -1, 42, 10);
            var b = episodes.start(scenario, -1, 42, 10);
            assertEquals(a.observation(), b.observation());
            assertNotEquals(a.observation(), episodes.start(scenario, -1, 43, 10).observation());
            var initial = b.observation();
            a.step(5);
            assertEquals(initial, b.observation());
            b.step(5);
            assertEquals(a.observation(), b.observation());
            profile.recipe = new SteamRecipe(1, 100);
            MachineProfile altered = profile;
            assertTrue(assertThrows(IOException.class, () -> PhysicsTrace.replay(file, altered)).getMessage()
                    .contains("Divergence"));
            if (System.getProperty("stfr.traceFixture") != null) {
                Path folder = Files.createDirectories(Paths.get(System.getProperty("stfr.traceFixture")));
                try (var paths = Files.list(directory)) {
                    for (var p : paths.toList())
                        Files.copy(p, folder.resolve(p.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } finally {
            StfrCoolingConfig.install(original);
            CompositeRegistry.install(catalog);
            StfrConfig.directGeneration = direct;
            Fluids.WATER = water;
            Fluids.STEAM = steam;
        }
    }

    @Test
    void bfSbSustainsGenerationWithFiniteCapsules() throws Exception {
        var machine = MachineProfile.load(null);
        var env = new ReactorEnvironment(ReactorScenario.load("bf_sb"), machine, 0);
        env.step(4526);
        assertEquals("ONLINE", env.status());
        assertEquals(100, env.core.shield);
        assertEquals(520, env.core.caseTemperature, 5);
        assertEquals(5000000, env.generated, 100000);
        for (int i = 2; i < 6; i++)
            assertTrue(env.amounts[i] < 100000);
    }

    @Test
    void timedEventsAndIndependentCapsules() throws Exception {
        var profile = MachineProfile.load(null);
        var preset = ReactorScenario.load("stabilizer_loss");
        var a = new ReactorEnvironment(preset, profile, 0);
        var b = new ReactorEnvironment(preset, profile, 0);
        a.command("lock north 0");
        a.command("fuel south tritium 1000");
        a.step(200);
        assertEquals(100000, a.amounts[2]);
        assertTrue(a.amounts[3] < 1000);
        assertEquals(100000, b.amounts[3]);
        assertFalse(a.done());
        a.step(1);
        assertEquals("STABILIZER_LOSS", a.status());
        assertThrows(IllegalArgumentException.class, () -> b.command("drain 1"));
    }

    @Test
    void shutdownStopsGenerationAndEndsAtGameDeadline() throws Exception {
        var profile = MachineProfile.load(null);
        var env = new ReactorEnvironment(ReactorScenario.load("dd_nominal"), profile, 0);
        env.command("shutdown");
        env.step(469);
        assertTrue(env.core.exists());
        assertEquals(0, env.generated);
        env.step(1);
        assertFalse(env.core.exists());
        env.step(670);
        assertEquals("OFFLINE", env.status());
    }

    @Test
    void protectiveStopConfirmsCriticalConditionsOnly() throws Exception {
        var machine = MachineProfile.load(null);
        var env = new ReactorEnvironment(ReactorScenario.load("bf_sb"), machine, 0);
        var guard = new ProtectiveStop();
        env.core.coreTemperature = 90_000_000;
        env.core.coolingRate = 100;
        for (int i = 0; i < 100; i++) {
            env.core.caseTemperature += 1;
            assertFalse(guard.tick(env, 6, false, false));
        }
        assertFalse(guard.active());
        env.core.caseTemperature = 3600;
        for (int i = 0; i < 20; i++) {
            env.core.caseTemperature += 1;
            guard.tick(env, 6, false, false);
        }
        assertTrue(guard.status().startsWith("RUNAWAY "));
        var loss = new ProtectiveStop();
        env.core.caseTemperature = 520;
        env.core.shieldStress = 120;
        for (int i = 0; i < 45; i++) {
            env.core.shield = 89 - i * .05;
            assertFalse(loss.tick(env, 6, false, false));
        }
        assertTrue(loss.status().startsWith("SHIELD_LOSS STRESS "));
    }

    @Test
    void automaticStopWaitsForInterlocksAndHandlesLateFailure() throws Exception {
        var machine = MachineProfile.load(null);
        var env = new ReactorEnvironment(ReactorScenario.load("bf_sb"), machine, 0);
        env.step(50);
        env.command("requestStop");
        env.command("breached 1");
        env.step(5);
        assertTrue(env.protectionStatus().startsWith("OPERATOR BREACH "));
        env.command("breached 0");
        env.command("stabilizers 5");
        env.step(5);
        assertTrue(env.protectionStatus().startsWith("OPERATOR STABILIZERS "));
        env.command("stabilizers 6");
        env.command("eject north");
        env.step(320);
        assertEquals("ONLINE", env.status());
        assertTrue(env.protectionStatus().startsWith("OPERATOR REFUELING "));
        env.command("fuel north balefire 100000");
        env.step(50);
        assertEquals("SHUTDOWN", env.status());
        env.command("stabilizers 5");
        env.step(470);
        assertEquals("SHUTDOWN_FAILURE", env.status());
    }

    @Test
    void customConfigsRemainReadOnly() throws Exception {
        var original = StfrCoolingConfig.current();
        var catalog = CompositeRegistry.current();
        try {
            Files.writeString(directory.resolve("reactor.json"), "{\"electricalEfficiency\":0.1}");
            MachineProfile.load(directory);
            assertEquals(.1, CompositeRegistry.current().settings.electricalEfficiency);
            assertEquals(1, directory.toFile().list().length);
        } finally {
            StfrCoolingConfig.install(original);
            CompositeRegistry.install(catalog);
        }
    }
}
