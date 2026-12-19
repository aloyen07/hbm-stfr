package fun.aloyenz.stfr.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.logic.TileEntityLogicDevice;

/** Resolves a single reactor through the data-cable network and its mainframe. */
public final class StfrLogicNetwork {

    private StfrLogicNetwork() {
    }

    private static final Map<World, TickCache> CACHE = new WeakHashMap<>();

    private static final class TickCache {

        long tick = Long.MIN_VALUE;
        final Map<BlockPos, Snapshot> secure = new HashMap<>(), raw = new HashMap<>();
    }

    public static void invalidate(World world) {
        if (world != null)
            CACHE.remove(world);
    }

    private static Snapshot cachedInspect(World world, BlockPos pos, boolean secure) {
        TickCache cache = CACHE.computeIfAbsent(world, ignored -> new TickCache());
        long tick = world.getTotalWorldTime();
        if (cache.tick != tick) {
            cache.tick = tick;
            cache.secure.clear();
            cache.raw.clear();
        }
        Map<BlockPos, Snapshot> entries = secure ? cache.secure : cache.raw;
        Snapshot result = entries.get(pos);
        if (result == null) {
            result = NetworkInspector.inspectCableComponent(world, pos, secure);
            entries.put(pos.toImmutable(), result);
        }
        return result;
    }

    public static final class Snapshot {

        public final int mainframes;
        public final int breakers;
        public final int ports;
        public final StfrReactor reactor;
        public final String issue;
        public final boolean ioAvailable;
        public UUID networkId;
        public BlockPos mainframePos;
        public boolean routingAvailable;
        boolean emergencyLink;

        public boolean statusAvailable() {
            return ioAvailable || emergencyLink;
        }

        public boolean canSend(StfrSignal signal) {
            return ioAvailable || emergencyLink && emergencyCommand(signal, reactor.runState(), reactor.stateTicks());
        }

        static boolean emergencyCommand(StfrSignal signal, StfrReactor.RunState state, int tick) {
            return signal == StfrSignal.SSTB && state == StfrReactor.RunState.TURBINE_OVERHEAT
                    && StfrTurbineOverheat.canRecover(tick);
        }

        public int activeMainframes, slotCapacity, slotDemand, slotsUsed, installedSlotCapacity, powerRequired;
        public Set<BlockPos> enabledDevices = Collections.emptySet();

        public boolean deviceAvailable(BlockPos pos) {
            return enabledDevices.contains(pos);
        }

        public Set<BlockPos> devices = Collections.emptySet();
        public Map<BlockPos, String> unavailableDevices = Collections.emptyMap();

        Snapshot(int mainframes, int breakers, int ports, StfrReactor reactor, String issue, boolean ioAvailable) {
            this.mainframes = mainframes;
            this.breakers = breakers;
            this.ports = ports;
            this.reactor = reactor;
            this.issue = issue;
            this.ioAvailable = ioAvailable && mainframes > 0 && reactor != null;
        }

        public boolean ready() {
            return ioAvailable && breakers >= 15;
        }
    }

    public static Snapshot inspect(World world, BlockPos pos) {
        // The physical cable component is authoritative. Uninos maintains a
        // short-lived endpoint cache for API consumers, which can still report
        // a severed link or omit a newly connected receiver for several ticks.
        return cachedInspect(world, pos, true);
    }

    /** Discovery for enrollment only; callers must never use this to send reactor commands. */
    public static Snapshot inspectRaw(World world, BlockPos pos) {
        return cachedInspect(world, pos, false);
    }

    /**
     * Shutdown disconnects only the physical breakers belonging to this reactor's cable component.
     */
    public static int openBreakers(World world, StfrReactor reactor) {
        List<BlockPos> positions = new ArrayList<>();
        for (TileEntity tile : world.loadedTileEntityList) {
            if (!(tile instanceof TileEntityLogicDevice) || tile.isInvalid())
                continue;
            TileEntityLogicDevice device = (TileEntityLogicDevice) tile;
            if (device.kind() == BlockLogicDevice.Kind.BREAKER && device.breakerClosed()
                    && inspect(world, tile.getPos()).reactor == reactor)
                positions.add(tile.getPos());
        }
        for (BlockPos pos : positions) {
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock() == STFRBlocks.LOGIC_BREAKER)
                world.setBlockState(pos, state.withProperty(BlockLogicDevice.CLOSED, false), 3);
        }
        return positions.size();
    }

    public static int slotCost(BlockLogicDevice.Kind kind) {
        switch (kind) {
            case TRANSMITTER :
            case RECEIVER :
            case DESTABILIZER :
            case CRASH_SUPPRESSOR :
                return StfrConfig.signalDeviceSlots;
            case ALARM :
                return StfrConfig.alarmSlots;
            case DETONATOR_CONNECTOR :
                return StfrConfig.detonatorSlots;
            case AUTOPILOT_1 :
            case AUTOPILOT_2 :
            case AUTOPILOT_3 :
                return StfrConfig.autopilotSlots;
            default :
                return 0;
        }
    }

    public static TileEntityLogicDevice coolingMainframe(World world, StfrReactor reactor) {
        for (BlockPos port : reactorPorts(world, reactor)) {
            Snapshot net = inspect(world, port);
            if (net.reactor != reactor || !net.routingAvailable || net.mainframePos == null)
                continue;
            TileEntity tile = world.getTileEntity(net.mainframePos);
            if (tile instanceof TileEntityLogicDevice frame && frame.mainframeOnline())
                return frame;
        }
        return null;
    }

    static List<BlockPos> reactorPorts(World world, StfrReactor reactor) {
        List<BlockPos> ports = new ArrayList<>();
        BlockPos origin = reactor.center.subtract(StfrStructureTemplate.CENTER);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (cell.defaultRole != StfrBlockRole.PORT)
                continue;
            BlockPos base = origin.add(cell.localPos);
            EnumFacing direction = StfrRadialSymmetry.sourceDirection(cell.localPos);
            for (BlockPos candidate : new BlockPos[]{base, base.offset(direction)})
                if (world.isBlockLoaded(candidate)
                        && world.getTileEntity(candidate) instanceof TileEntityMultiFluidPort)
                    ports.add(candidate);
        }
        return ports;
    }

    /** Physical port redundancy, independent of the shared reactor inventory allocation. */
    public static int connectedStabilizers(World world, StfrReactor reactor) {
        int mask = 0;
        BlockPos mainframe = null;
        UUID identity = null;
        BlockPos origin = reactor.center.subtract(StfrStructureTemplate.CENTER);
        for (BlockPos port : reactorPorts(world, reactor)) {
            Snapshot net = inspect(world, port);
            if (net.reactor != reactor || !net.routingAvailable || net.mainframePos == null)
                continue;
            if (mainframe == null) {
                mainframe = net.mainframePos;
                identity = net.networkId;
            }
            if (!mainframe.equals(net.mainframePos) && (identity == null || !identity.equals(net.networkId)))
                continue;
            EnumFacing side = StfrRadialSymmetry.sourceDirection(port.subtract(origin));
            if (side != null)
                mask |= 1 << side.ordinal();
        }
        return Integer.bitCount(mask);
    }

    /** Reactor fluids are shared by every intact, allocated port. */
    public static boolean portAccess(World world, StfrReactor reactor, BlockPos port) {
        if (!reactor.portOperational(world, port))
            return false;
        for (BlockPos connected : reactorPorts(world, reactor)) {
            Snapshot snapshot = inspect(world, connected);
            if (snapshot.reactor == reactor && snapshot.ioAvailable && snapshot.deviceAvailable(port))
                return true;
        }
        return false;
    }
}
