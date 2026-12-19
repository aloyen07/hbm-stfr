package fun.aloyenz.stfr.tile.fluid;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CompletableFuture;

import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.test.StfrDeviceTestWorld;

final class PortAccessTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void parallelQueriesCannotBuildTheNetworkBeforePublication() {
        StfrDeviceTestWorld world = new StfrDeviceTestWorld() {

            @Override
            public long getTotalWorldTime() {
                throw new AssertionError("Worker attempted to resolve the tick cache");
            }
        };
        PortAccess access = new PortAccess(version -> {
            throw new AssertionError("Worker attempted to traverse the network");
        });
        CompletableFuture<?>[] workers = new CompletableFuture<?>[16];
        for (int i = 0; i < workers.length; i++)
            workers[i] = CompletableFuture.runAsync(() -> {
                assertSame(PortAccess.Decision.CLOSED, access.get(world));
            });
        CompletableFuture.allOf(workers).join();
    }

    @Test
    void publishedAccessIsRevokedOnInvalidationAndTickChange() {
        StfrDeviceTestWorld world = new StfrDeviceTestWorld();
        var first = StfrLogicNetwork.accessVersion(world);
        assertTrue(first.valid());
        StfrLogicNetwork.invalidate(world);
        assertFalse(first.valid());
        var second = StfrLogicNetwork.accessVersion(world);
        assertTrue(second.valid());
        world.time++;
        assertTrue(StfrLogicNetwork.accessVersion(world).valid());
        assertFalse(second.valid());
    }
}
