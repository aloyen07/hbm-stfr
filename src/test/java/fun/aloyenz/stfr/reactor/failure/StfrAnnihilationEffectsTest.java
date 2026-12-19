package fun.aloyenz.stfr.reactor.failure;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;
import fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest;

class StfrAnnihilationEffectsTest {

    private int step(StfrCoreSimulation core) {
        core.tick(new StfrPhysicsAcceptanceTest.Storage(), 6, 0, 100, 0, 0, 0, 0, false, 1);
        return StfrAnnihilationEffects.particleCount(core.composite(), CompositeRegistry.current());
    }

    @Test
    void requiresActualConsumptionEveryTick() {
        var core = new StfrCoreSimulation();
        core.beginStartup();
        core.inject("antimatter", 100);
        assertEquals(0, step(core));
        core.inject("deuterium", 1000);
        assertTrue(step(core) > 0);
        assertEquals(0, step(core));
    }

    @Test
    void onePercentFeedIsVisibleForEachAntimatterType() {
        for (var material : CompositeRegistry.current().substances.values()) {
            if (!"antimatter".equals(material.kind))
                continue;
            var core = new StfrCoreSimulation();
            core.beginStartup();
            core.inject("deuterium", 100000);
            var feed = new StfrFuelFeed();
            for (int i = 0; i < 3; i++) {
                feed.tick(core, StfrFuelFeed.demand(1), material.id, () -> 1);
                assertEquals(2, step(core), material.id);
            }
            feed.tick(core, StfrFuelFeed.demand(100), material.id, () -> 1);
            assertEquals(6, step(core), material.id);
        }
    }
}
