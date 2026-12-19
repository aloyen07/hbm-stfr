package fun.aloyenz.stfr.logic;

import static fun.aloyenz.stfr.logic.StfrLogicNetwork.*;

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
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.api.data.IDataMachine;
import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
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

    record Result(Snapshot connected, Snapshot disconnected) {

        Snapshot forStart(BlockPos start, boolean machine) {
            return (machine ? connected.deviceAvailable(start) : connected.activeMainframes > 0)
                    ? connected
                    : disconnected;
        }
    }

    static Result inspectMachines(World world, Set<BlockPos> endpoints, boolean hasCable, boolean secure) {
        List<IDataMachine> machines = new ArrayList<>(endpoints.size());
        for (BlockPos pos : endpoints)
            if (world.getTileEntity(pos) instanceof IDataMachine machine)
                machines.add(machine);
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
            if (found != null && !operational(world, found, port)) {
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
        // Only a directly cabled multi-fluid port can establish found. The extra
        // ports added for capacity accounting cannot establish this link.
        boolean emergencyLink = hasCable && !conflicting && !identityConflict && found != null && activeFrames > 0
                && (found.runState() == StfrReactor.RunState.TURBINE_OVERHEAT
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
        else
            issue = null;
        String disconnectedIssue = issue == null
                ? "DEVICE DISCONNECTED: CAPACITY"
                : emergencyLink && operatingPorts == 0 ? "NO OPERATIONAL PORT" : issue;
        if (issue == null) {
            if (allocation.demand > allocation.capacity)
                issue = "NETWORK OVER CAPACITY";
            else if (breakers < 15)
                issue = "NEED 15 CLOSED BREAKERS";
            else
                issue = "READY";
        }
        Snapshot connected = new Snapshot(frames.size(), breakers, ports, conflicting ? null : found, issue,
                !identityConflict && operatingPorts > 0 && activeFrames > 0);
        connected.emergencyLink = emergencyLink;
        Snapshot disconnected = new Snapshot(frames.size(), breakers, ports, connected.reactor, disconnectedIssue,
                false);
        if (secure)
            allDevices.retainAll(enabled);
        for (Snapshot result : new Snapshot[]{connected, disconnected}) {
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
            result.devices = Collections.unmodifiableSet(allDevices);
        }
        return new Result(connected, disconnected);
    }

}
