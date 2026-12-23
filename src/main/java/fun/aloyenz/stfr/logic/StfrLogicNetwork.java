package fun.aloyenz.stfr.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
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
import fun.aloyenz.stfr.reactor.structure.StfrReactorPorts;
import fun.aloyenz.stfr.reactor.structure.StfrStructureValidator;
import fun.aloyenz.stfr.structure.StfrPortLayout;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.logic.TileEntityLogicDevice;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

/** Resolves a single reactor through the data-cable network and its mainframe. */
public final class StfrLogicNetwork {

    private StfrLogicNetwork() {
    }

    private static final Map<World, TickCache> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    /** Readers on HBM workers can check revocation without accessing the world's maps. */
    public static final class AccessVersion {

        private volatile boolean valid = true;

        private AccessVersion() {
        }

        public boolean valid() {
            return valid;
        }
    }

    private static final class ReactorCache {

        List<BlockPos> ports;
        TileEntityStructureAnalyzer analyzer;
        boolean analyzerChecked;
        final Map<EnumFacing, Boolean> integrity = new EnumMap<>(EnumFacing.class);
    }

    private static final class TickCache {

        final long tick;
        final AccessVersion version = new AccessVersion();
        final NetworkTopology topology = new NetworkTopology();
        final Map<BlockPos, Snapshot> secure = new HashMap<>(), raw = new HashMap<>();
        final Map<StfrReactor, ReactorCache> reactors = new IdentityHashMap<>();

        TickCache(long tick) {
            this.tick = tick;
        }

        ReactorCache reactor(StfrReactor reactor) {
            return reactors.computeIfAbsent(reactor, r -> new ReactorCache());
        }

        boolean nearReactor(BlockPos pos) {
            for (StfrReactor reactor : reactors.keySet()) {
                BlockPos center = reactor.center;
                int radius = StfrStructureTemplate.SIZE / 2 + 1;
                if (Math.abs(pos.getX() - center.getX()) <= radius && Math.abs(pos.getZ() - center.getZ()) <= radius
                        && Math.abs(pos.getY() - center.getY()) <= radius)
                    return true;
                // An analyzer can sit below the reactor's bounding box.
                if (pos.getX() == center.getX() && pos.getZ() == center.getZ()) {
                    int offset = center.getY() - StfrStructureTemplate.CENTER.getY() - pos.getY();
                    if (offset >= 1 && offset <= 16)
                        return true;
                }
            }
            return false;
        }

        boolean watchesChunk(int x, int z) {
            for (StfrReactor reactor : reactors.keySet()) {
                // The structure and outer port mounts extend at most 15 blocks from the center.
                if (Math.abs((reactor.center.getX() >> 4) - x) <= 1 && Math.abs((reactor.center.getZ() >> 4) - z) <= 1)
                    return true;
            }
            return topology.watchesChunk(x, z);
        }
    }

    static void invalidateChunk(World world, int x, int z) {
        TickCache cache = CACHE.get(world);
        if (cache != null && cache.watchesChunk(x, z))
            invalidate(world);
    }

    public static void invalidate(World world) {
        if (world == null)
            return;
        TickCache previous = CACHE.remove(world);
        if (previous != null)
            previous.version.valid = false;
    }

    static void invalidateAt(World world, BlockPos pos) {
        TickCache cache = CACHE.get(world);
        if (cache != null && (cache.topology.watches(pos) || cache.nearReactor(pos)))
            invalidate(world);
    }

    private static TickCache current(World world) {
        long tick = world.getTotalWorldTime();
        TickCache cache = CACHE.get(world);
        if (cache == null || cache.tick != tick) {
            if (cache != null)
                cache.version.valid = false;
            cache = new TickCache(tick);
            CACHE.put(world, cache);
        }
        return cache;
    }

    /** Ports discard local access decisions on same-tick changes as well as tick boundaries. */
    public static AccessVersion accessVersion(World world) {
        return current(world).version;
    }

    private static Snapshot cachedInspect(World world, BlockPos pos, boolean secure) {
        TickCache cache = current(world);
        Map<BlockPos, Snapshot> entries = secure ? cache.secure : cache.raw;
        Snapshot result = entries.get(pos);
        if (result == null) {
            result = cache.topology.inspect(world, pos.toImmutable(), secure);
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

        /** A disconnected panel can report its own breakers without granting reactor I/O. */
        public int detachedPanelBreakers(UUID expectedNetwork) {
            return reactor == null && ports == 0 && mainframes > 0 && expectedNetwork != null
                    && expectedNetwork.equals(networkId) ? breakers : 0;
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
        ReactorCache cache = current(world).reactor(reactor);
        if (cache.ports == null) {
            List<BlockPos> ports = new ArrayList<>();
            BlockPos origin = reactor.center.subtract(StfrStructureTemplate.CENTER);
            for (BlockPos local : StfrPortLayout.positions()) {
                BlockPos candidate = origin.add(local);
                if (world.isBlockLoaded(candidate)
                        && world.getTileEntity(candidate) instanceof TileEntityMultiFluidPort)
                    ports.add(candidate);
            }
            cache.ports = ports;
        }
        return cache.ports;
    }

    static boolean operational(World world, StfrReactor reactor, BlockPos port) {
        if (!reactor.portOperational(port))
            return false;
        EnumFacing side = StfrPortLayout
                .direction(port.subtract(reactor.center.subtract(StfrStructureTemplate.CENTER)));
        ReactorCache cache = current(world).reactor(reactor);
        if (!cache.analyzerChecked) {
            cache.analyzer = StfrStructureValidator.matchingAnalyzer(world, reactor.center);
            cache.analyzerChecked = true;
        }
        Boolean intact = cache.integrity.get(side);
        if (intact == null) {
            intact = StfrReactorPorts.sectionIntact(world, reactor, side, cache.analyzer);
            cache.integrity.put(side, intact);
        }
        return intact;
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
        if (!operational(world, reactor, port))
            return false;
        for (BlockPos connected : reactorPorts(world, reactor)) {
            Snapshot snapshot = inspect(world, connected);
            if (snapshot.reactor == reactor && snapshot.ioAvailable && snapshot.deviceAvailable(port))
                return true;
        }
        return false;
    }
}
