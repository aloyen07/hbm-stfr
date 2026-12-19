package fun.aloyenz.stfr.logic;

import static fun.aloyenz.stfr.logic.NetworkTopology.Node.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.NetworkTopology.Node;
import fun.aloyenz.stfr.logic.StfrLogicNetwork.Snapshot;

final class NetworkTopologyTest {

    private final BlockPos origin = new BlockPos(0, 64, 0);
    private final Map<BlockPos, Node> layout = new HashMap<>();
    private final NetworkTopology topology = new NetworkTopology();

    private Node read(BlockPos pos) {
        return layout.getOrDefault(pos, EMPTY);
    }

    @Test
    void fiftyEndpointsShareOneBusAndReadEachPositionOnce() {
        Set<BlockPos> visited = new HashSet<>();
        Function<BlockPos, Node> lookup = pos -> {
            assertTrue(visited.add(pos), () -> "Repeated world lookup at " + pos);
            return read(pos);
        };
        for (int i = 0; i < 100; i++)
            layout.put(origin.east(i), CABLE);
        for (int i = 0; i < 50; i++)
            layout.put(origin.east(i * 2).up(), ENDPOINT);
        NetworkTopology.Bus bus = topology.resolve(origin.up(), lookup);
        assertEquals(50, bus.endpoints.size());
        for (BlockPos endpoint : bus.endpoints)
            assertSame(bus, topology.resolve(endpoint, lookup));
        assertTrue(topology.watches(origin.east(99)));
        assertTrue(topology.watchesChunk(-1, 0));
        assertFalse(topology.watchesChunk(10, 0));
        assertFalse(topology.watches(origin.up(10)));
    }

    @Test
    void sharedEndpointDoesNotJoinTheTwoBuses() {
        layout.put(origin, ENDPOINT);
        layout.put(origin.west(), CABLE);
        layout.put(origin.east(), CABLE);
        layout.put(origin.west(2), FRAME);
        layout.put(origin.east(2), FRAME);
        assertEquals(Set.of(origin, origin.west(2), origin.east(2)), topology.resolve(origin, this::read).endpoints);
        assertEquals(Set.of(origin, origin.west(2)), topology.resolve(origin.west(), this::read).endpoints);
        assertEquals(Set.of(origin, origin.east(2)), topology.resolve(origin.east(), this::read).endpoints);
    }

    @Test
    void racksOnlyConnectVerticallyAndNewTickSeesCableRemoval() {
        layout.put(origin, FRAME);
        layout.put(origin.up(), FRAME);
        layout.put(origin.east(), FRAME);
        layout.put(origin.west(), CABLE);
        layout.put(origin.west(2), ENDPOINT);
        NetworkTopology.Bus rack = topology.resolve(origin, this::read);
        assertSame(rack, topology.resolve(origin.up(), this::read));
        assertNotSame(rack, topology.resolve(origin.east(), this::read));
        assertTrue(rack.endpoints.contains(origin.west(2)));
        layout.remove(origin.west());
        NetworkTopology nextTick = new NetworkTopology();
        assertNull(nextTick.resolve(origin.west(2), this::read));
        assertFalse(nextTick.resolve(origin, this::read).endpoints.contains(origin.west(2)));
    }

    @Test
    void disabledDeviceCannotUseSharedEmergencyLink() {
        Snapshot enabled = new Snapshot(1, 0, 1, null, "EMERGENCY LINK", false);
        enabled.emergencyLink = true;
        enabled.activeMainframes = 1;
        enabled.enabledDevices = Set.of(origin);
        Snapshot disabled = new Snapshot(1, 0, 1, null, "NO OPERATIONAL PORT", false);
        NetworkInspector.Result result = new NetworkInspector.Result(enabled, disabled);
        assertTrue(result.forStart(origin, true).statusAvailable());
        assertFalse(result.forStart(origin.up(), true).statusAvailable());
        assertTrue(result.forStart(origin.up(), false).statusAvailable());
    }
}
