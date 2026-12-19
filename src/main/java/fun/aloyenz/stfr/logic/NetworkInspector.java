package fun.aloyenz.stfr.logic;

import static fun.aloyenz.stfr.logic.StfrLogicNetwork.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.api.data.IDataMachine;
import fun.aloyenz.stfr.block.logic.BlockDataCable;
import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.block.logic.BlockLogicMainframe;
import fun.aloyenz.stfr.reactor.StfrManager;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.security.StfrAccessPolicy;
import fun.aloyenz.stfr.security.StfrSecurity;
import fun.aloyenz.stfr.security.StfrSecurityData;
import fun.aloyenz.stfr.tile.fluid.TileEntityMultiFluidPort;
import fun.aloyenz.stfr.tile.logic.TileEntityLogicDevice;

final class NetworkInspector {

    private NetworkInspector() {
    }

    private static int retention(BlockLogicDevice.Kind kind) {
        switch (kind) {
            case DETONATOR_CONNECTOR :
                return 0;
            case RECEIVER :
                return 1;
            case AUTOPILOT_1 :
            case AUTOPILOT_2 :
            case AUTOPILOT_3 :
                return 3;
            default :
                return 2;
        }
    }

    private record Identity(UUID id, TileEntityLogicDevice frame, boolean conflict) {

    }

    private static Identity resolveIdentity(World world, List<TileEntityLogicDevice> frames) {
        UUID networkId = null;
        TileEntityLogicDevice identityFrame = null;
        boolean identityConflict = false;
        // Prefer an established access policy. New rack members inherit its identity;
        // two independently configured protected networks cannot silently merge.
        Set<UUID> configured = new HashSet<>();
        if (!world.isRemote)
            for (TileEntityLogicDevice frame : frames) {
                if (!frame.getTileData().hasUniqueId("stfrNetworkIdentity"))
                    continue;
                UUID id = frame.getTileData().getUniqueId("stfrNetworkIdentity");
                if (StfrSecurityData.get(world).policy(id).initialized()) {
                    configured.add(id);
                    if (identityFrame == null)
                        identityFrame = frame;
                }
            }
        identityConflict = configured.size() > 1;
        if (identityFrame == null)
            for (TileEntityLogicDevice frame : frames)
                if (frame.getTileData().hasUniqueId("stfrNetworkIdentity")) {
                    identityFrame = frame;
                    break;
                }
        if (identityFrame == null && !frames.isEmpty())
            identityFrame = frames.get(0);
        if (identityFrame != null && !identityConflict) {
            networkId = StfrSecurity.networkId(identityFrame);
            if (networkId != null && !world.isRemote)
                for (TileEntityLogicDevice frame : frames) {
                    if (!networkId.equals(frame.getTileData().getUniqueId("stfrNetworkIdentity"))) {
                        frame.getTileData().setUniqueId("stfrNetworkIdentity", networkId);
                        frame.markDirty();
                    }
                    if (!StfrSecurity.enrolled(frame, networkId))
                        StfrSecurity.enroll(frame, networkId);
                }
        }
        return new Identity(networkId, identityFrame, identityConflict);
    }

    private static Snapshot inspectMachines(World world, Iterable<IDataMachine> machines, boolean hasCable,
            boolean secure, BlockPos start) {
        List<TileEntityLogicDevice> frames = new ArrayList<>();
        for (IDataMachine machine : machines)
            if (machine instanceof TileEntityLogicDevice
                    && ((TileEntityLogicDevice) machine).kind() == BlockLogicDevice.Kind.MAINFRAME)
                frames.add((TileEntityLogicDevice) machine);
        frames.sort(Comparator.comparingLong(frame -> frame.getPos().toLong()));
        Identity identity = resolveIdentity(world, frames);
        UUID networkId = identity.id();
        TileEntityLogicDevice identityFrame = identity.frame();
        boolean identityConflict = identity.conflict();
        StfrAccessPolicy policy = networkId == null || world.isRemote
                ? null
                : StfrSecurityData.get(world).policy(networkId);
        boolean protectedNetwork = policy != null && policy.enabled();
        int activeFrames = 0, capacity = 0, installedCapacity = 0, powerRequired = 0, breakers = 0, ports = 0;
        BlockPos mainframePos = identityFrame == null ? null : identityFrame.getPos();
        for (TileEntityLogicDevice frame : frames) {
            installedCapacity += frame.mainframeSlotCapacity();
            powerRequired += frame.mainframeEnergyCost();
            if (frame.mainframeOnline()) {
                capacity += frame.mainframeSlotCapacity();
                if (activeFrames++ == 0)
                    mainframePos = frame.getPos();
            }
        }
        Set<BlockPos> allDevices = new HashSet<>();
        Map<BlockPos, String> unavailable = new LinkedHashMap<>();
        List<StfrNetworkCapacity.Device> requests = new ArrayList<>();
        StfrReactor found = null;
        boolean conflicting = false;
        Set<Long> portIds = new HashSet<>();
        for (IDataMachine machine : machines) {
            if (!(machine instanceof TileEntity))
                continue;
            TileEntity tile = (TileEntity) machine;
            if (tile.isInvalid() || tile.getWorld() != world)
                continue;
            if (tile instanceof TileEntityLogicDevice) {
                TileEntityLogicDevice logic = (TileEntityLogicDevice) tile;
                if (protectedNetwork && !StfrSecurity.enrolled(tile, networkId)) {
                    unavailable.put(tile.getPos().toImmutable(), "not_enrolled");
                    continue;
                }
                allDevices.add(tile.getPos());
                if (logic.kind() == BlockLogicDevice.Kind.BREAKER && logic.breakerClosed())
                    breakers++;
                if (logic.kind() != BlockLogicDevice.Kind.MAINFRAME)
                    requests.add(new StfrNetworkCapacity.Device(tile.getPos().toLong(), slotCost(logic.kind()),
                            retention(logic.kind())));
            } else if (tile instanceof TileEntityMultiFluidPort) {
                ports++;
                portIds.add(tile.getPos().toLong());
                requests.add(new StfrNetworkCapacity.Device(tile.getPos().toLong(), StfrConfig.portSlots, 4));
                StfrReactor reactor = StfrManager.get(world).forPort(tile.getPos());
                if (reactor != null) {
                    if (found != null && found != reactor)
                        conflicting = true;
                    found = reactor;
                }
            }
        }
        // The ports access one reactor-wide store. Only one port needs a data
        // cable, but every installed port still occupies its own two slots.
        if (found != null && !conflicting)
            for (BlockPos port : reactorPorts(world, found))
                if (portIds.add(port.toLong())) {
                    ports++;
                    requests.add(new StfrNetworkCapacity.Device(port.toLong(), StfrConfig.portSlots, 4));
                }
        StfrNetworkCapacity.Allocation allocation = StfrNetworkCapacity.allocate(capacity, requests);
        Set<BlockPos> enabled = new HashSet<>();
        for (long key : allocation.enabled)
            enabled.add(BlockPos.fromLong(key));
        for (TileEntityLogicDevice frame : frames)
            if (frame.mainframeOnline())
                enabled.add(frame.getPos());
        for (TileEntityLogicDevice frame : frames)
            if (!frame.mainframeOnline())
                unavailable.put(frame.getPos().toImmutable(), "mainframe_power");
        int operatingPorts = 0;
        for (long key : portIds) {
            BlockPos port = BlockPos.fromLong(key);
            if (found != null && !found.portOperational(world, port)) {
                enabled.remove(port);
                unavailable.put(port.toImmutable(), "port_damaged");
            }
            if (found != null && enabled.contains(port))
                operatingPorts++;
        }
        for (StfrNetworkCapacity.Device request : requests) {
            BlockPos device = BlockPos.fromLong(request.id);
            if (!enabled.contains(device) && !unavailable.containsKey(device))
                unavailable.put(device.toImmutable(), "no_slot");
        }
        boolean startAvailable = enabled.contains(start);
        if (!(world.getTileEntity(start) instanceof IDataMachine))
            startAvailable = activeFrames > 0;
        // Only a directly cabled multi-fluid port can establish found. The extra
        // ports added for capacity accounting cannot establish this link.
        boolean emergencyLink = hasCable && !conflicting && !identityConflict && found != null && activeFrames > 0
                && startAvailable && (found.runState() == StfrReactor.RunState.TURBINE_OVERHEAT
                        || found.runState() == StfrReactor.RunState.CORE_VAPORIZING);
        String issue;
        if (!hasCable)
            issue = "NO CABLE NETWORK";
        else if (frames.isEmpty())
            issue = "NO MAINFRAME";
        else if (identityConflict)
            issue = "CONFLICTING NETWORK IDENTITIES";
        else if (conflicting)
            issue = "MULTIPLE REACTORS";
        else if (activeFrames == 0)
            issue = "MAINFRAME NEEDS POWER";
        else if (found == null)
            issue = "NO REACTOR PORT";
        else if (operatingPorts == 0)
            issue = emergencyLink ? "EMERGENCY LINK" : "NO OPERATIONAL PORT";
        else if (!startAvailable)
            issue = "DEVICE DISCONNECTED: CAPACITY";
        else if (allocation.demand > allocation.capacity)
            issue = "NETWORK OVER CAPACITY";
        else if (breakers < 15)
            issue = "NEED 15 CLOSED BREAKERS";
        else
            issue = "READY";
        Snapshot result = new Snapshot(frames.size(), breakers, ports, conflicting ? null : found, issue,
                !identityConflict && operatingPorts > 0 && activeFrames > 0 && startAvailable);
        result.emergencyLink = emergencyLink;
        result.routingAvailable = !identityConflict && !conflicting && found != null && operatingPorts > 0
                && activeFrames > 0;
        result.networkId = networkId;
        result.mainframePos = mainframePos;
        result.activeMainframes = activeFrames;
        result.slotCapacity = allocation.capacity;
        result.slotDemand = allocation.demand;
        result.slotsUsed = allocation.used;
        result.installedSlotCapacity = installedCapacity;
        result.powerRequired = powerRequired;
        result.enabledDevices = Collections.unmodifiableSet(enabled);
        result.unavailableDevices = Collections.unmodifiableMap(unavailable);
        if (secure)
            allDevices.retainAll(enabled);
        result.devices = Collections.unmodifiableSet(allDevices);
        return result;
    }

    /** Cables and vertical Mainframe racks form the bus; other devices remain endpoints. */
    static Snapshot inspectCableComponent(World world, BlockPos start, boolean secure) {
        if (world.getTileEntity(start) instanceof IDataMachine machine && !machine.acceptsDataCable())
            return inspectMachines(world, Collections.emptySet(), false, secure, start);
        Set<BlockPos> visitedCables = new HashSet<>(), visitedFrames = new HashSet<>(), endpoints = new HashSet<>();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        collectEndpoint(world, start, endpoints);
        enqueueBus(world, start, pending, visitedCables, visitedFrames);
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos neighbour = start.offset(side);
            if (world.isBlockLoaded(start) && world.getBlockState(start).getBlock() instanceof BlockLogicMainframe
                    && world.isBlockLoaded(neighbour)
                    && world.getBlockState(neighbour).getBlock() instanceof BlockLogicMainframe
                    && !side.getAxis().isVertical())
                continue;
            enqueueBus(world, neighbour, pending, visitedCables, visitedFrames);
        }
        while (!pending.isEmpty()) {
            BlockPos node = pending.removeFirst();
            for (EnumFacing side : EnumFacing.VALUES) {
                BlockPos neighbour = node.offset(side);
                if (!world.isBlockLoaded(neighbour))
                    continue;
                boolean frame = world.getBlockState(neighbour).getBlock() instanceof BlockLogicMainframe;
                // Adjacent frames join directly only along the stacking axis.
                if (frame && visitedFrames.contains(node) && !side.getAxis().isVertical())
                    continue;
                enqueueBus(world, neighbour, pending, visitedCables, visitedFrames);
                collectEndpoint(world, neighbour, endpoints);
            }
        }
        endpoints.addAll(visitedFrames);
        Set<IDataMachine> machines = new HashSet<>();
        for (BlockPos endpoint : endpoints) {
            TileEntity tile = world.getTileEntity(endpoint);
            if (tile instanceof IDataMachine)
                machines.add((IDataMachine) tile);
        }
        return inspectMachines(world, machines, !visitedCables.isEmpty() || !visitedFrames.isEmpty(), secure, start);
    }

    private static void enqueueBus(World world, BlockPos pos, ArrayDeque<BlockPos> pending, Set<BlockPos> cables,
            Set<BlockPos> frames) {
        if (!world.isBlockLoaded(pos))
            return;
        if (BlockDataCable.isDataCable(world.getBlockState(pos).getBlock())) {
            if (cables.add(pos))
                pending.addLast(pos);
        } else if (world.getBlockState(pos).getBlock() instanceof BlockLogicMainframe && frames.add(pos))
            pending.addLast(pos);
    }

    private static void collectEndpoint(World world, BlockPos pos, Set<BlockPos> endpoints) {
        if (!world.isBlockLoaded(pos))
            return;
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof IDataMachine machine && machine.acceptsDataCable() && !tile.isInvalid())
            endpoints.add(pos);
    }
}
