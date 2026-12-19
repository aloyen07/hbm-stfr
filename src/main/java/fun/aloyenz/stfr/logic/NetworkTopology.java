package fun.aloyenz.stfr.logic;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.api.data.IDataMachine;
import fun.aloyenz.stfr.block.logic.BlockDataCable;
import fun.aloyenz.stfr.block.logic.BlockLogicMainframe;

/** One flood fill per physical bus per tick. Endpoints never bridge adjacent buses. */
final class NetworkTopology {

    private final Map<BlockPos, Bus> buses = new HashMap<>();
    private final Map<BlockPos, Node> nodes = new HashMap<>();

    enum Node {

        CABLE,
        FRAME,
        ENDPOINT,
        EMPTY
    }

    private static Node read(World world, BlockPos pos) {
        if (!world.isBlockLoaded(pos))
            return Node.EMPTY;
        Block block = world.getBlockState(pos).getBlock();
        if (BlockDataCable.isDataCable(block))
            return Node.CABLE;
        if (block instanceof BlockLogicMainframe)
            return Node.FRAME;
        TileEntity tile = world.getTileEntity(pos);
        return tile instanceof IDataMachine machine && !tile.isInvalid() && machine.acceptsDataCable()
                ? Node.ENDPOINT
                : Node.EMPTY;
    }

    static final class Bus {

        final Set<BlockPos> endpoints = new HashSet<>();
        NetworkInspector.Result secure, raw;

        NetworkInspector.Result inspect(World world, boolean protectedView, boolean wired) {
            if (protectedView) {
                if (secure == null)
                    secure = NetworkInspector.inspectMachines(world, endpoints, wired, true);
                return secure;
            }
            if (raw == null)
                raw = NetworkInspector.inspectMachines(world, endpoints, wired, false);
            return raw;
        }
    }

    boolean watchesChunk(int x, int z) {
        for (BlockPos pos : nodes.keySet())
            if ((pos.getX() >> 4) == x && (pos.getZ() >> 4) == z)
                return true;
        return false;
    }

    boolean watches(BlockPos pos) {
        return nodes.containsKey(pos);
    }

    StfrLogicNetwork.Snapshot inspect(World world, BlockPos start, boolean secure) {
        TileEntity tile = world.getTileEntity(start);
        if (tile instanceof IDataMachine machine && !machine.acceptsDataCable()) {
            nodes.put(start, Node.EMPTY);
            return new Bus().inspect(world, secure, false).disconnected();
        }
        Bus bus = resolve(start, pos -> read(world, pos));
        boolean wired = bus != null;
        if (!wired) {
            bus = new Bus();
            if (tile instanceof IDataMachine && !tile.isInvalid())
                bus.endpoints.add(start);
        }
        return bus.inspect(world, secure, wired).forStart(start, tile instanceof IDataMachine);
    }

    Bus resolve(BlockPos start, Function<BlockPos, Node> lookup) {
        Bus bus = find(start, lookup);
        if (bus != null)
            return bus;
        // Only this endpoint sees the union. Neither bus inherits the other one's devices.
        Bus union = null;
        for (EnumFacing side : EnumFacing.VALUES) {
            Bus next = find(start.offset(side), lookup);
            if (next == null || next == bus)
                continue;
            if (bus == null)
                bus = next;
            else {
                if (union == null) {
                    union = new Bus();
                    union.endpoints.addAll(bus.endpoints);
                }
                union.endpoints.addAll(next.endpoints);
            }
        }
        return union == null ? bus : union;
    }

    private Bus find(BlockPos pos, Function<BlockPos, Node> lookup) {
        Bus known = buses.get(pos);
        if (known != null)
            return known;
        Node start = nodes.computeIfAbsent(pos, lookup);
        if (start != Node.CABLE && start != Node.FRAME)
            return null;
        Bus bus = new Bus();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        buses.put(pos, bus);
        pending.add(pos);
        while (!pending.isEmpty()) {
            BlockPos node = pending.removeFirst();
            boolean frame = nodes.get(node) == Node.FRAME;
            if (frame)
                bus.endpoints.add(node);
            for (EnumFacing side : EnumFacing.VALUES) {
                BlockPos neighbour = node.offset(side);
                if (buses.containsKey(neighbour))
                    continue;
                Node adjacent = nodes.computeIfAbsent(neighbour, lookup);
                if (frame && adjacent == Node.FRAME && !side.getAxis().isVertical())
                    continue;
                if (adjacent == Node.FRAME || adjacent == Node.CABLE) {
                    buses.put(neighbour, bus);
                    pending.addLast(neighbour);
                } else if (adjacent == Node.ENDPOINT) {
                    bus.endpoints.add(neighbour);
                }
            }
        }
        return bus;
    }
}
