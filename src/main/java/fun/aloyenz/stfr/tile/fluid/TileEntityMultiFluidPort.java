package fun.aloyenz.stfr.tile.fluid;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.hbm.api.energymk2.IEnergyProviderMK2;
import com.hbm.api.energymk2.IEnergyReceiverMK2;
import com.hbm.api.fluidmk2.IFluidStandardTransceiverMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.lib.ForgeDirection;
import com.hbm.tileentity.network.ICachedPipeConnections;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import fun.aloyenz.stfr.api.data.IDataMachine;
import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.logic.StfrLogicNetwork.AccessVersion;
import fun.aloyenz.stfr.reactor.StfrManager;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.fuel.StfrFluids;
import fun.aloyenz.stfr.reactor.simulation.StfrResourceNetwork;
import fun.aloyenz.stfr.reactor.structure.StfrStructureValidator;
import fun.aloyenz.stfr.structure.StfrPortLayout;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.PortAccess.Decision;

/** A port is an access point to reactor-wide storage. Legacy local tanks migrate once. */
public final class TileEntityMultiFluidPort extends TileEntity
        implements
            ITickable,
            IDataMachine,
            IFluidStandardTransceiverMK2,
            IEnergyReceiverMK2,
            IEnergyProviderMK2 {

    private final FluidTankNTM oldWater = new FluidTankNTM(Fluids.WATER, 600_000).withOwner(this);
    private final FluidTankNTM oldLube = new FluidTankNTM(Fluids.LUBRICANT, 1_000).withOwner(this);
    private final FluidTankNTM oldSteam = new FluidTankNTM(Fluids.SUPERHOTSTEAM, 14_000_000).withOwner(this);
    private final FluidTankNTM oldProducts = new FluidTankNTM(Fluids.HELIUM4, 100_000).withOwner(this);
    private long oldPower;
    private transient boolean migrated;
    private final PortAccess accessCache = new PortAccess(this::resolveAccess);

    private Decision access() {
        if (world == null || world.isRemote || isInvalid())
            return Decision.CLOSED;
        return accessCache.get(world);
    }

    public void publishAccess() {
        access();
    }

    private Decision resolveAccess(AccessVersion version) {
        StfrReactor reactor = StfrManager.get(world).forPort(pos);
        StfrResourceNetwork network = reactor != null && StfrLogicNetwork.portAccess(world, reactor, pos)
                ? reactor.resources()
                : null;
        if (network != null && !migrated)
            migrate(network);
        return new Decision(version, reactor, network);
    }

    private StfrReactor reactor() {
        return access().reactor();
    }

    private StfrResourceNetwork network() {
        return access().network();
    }

    private void migrate(StfrResourceNetwork n) {
        n.add(n.water(), oldWater.getFill());
        n.add(n.lubricant(), oldLube.getFill());
        n.add(n.steam(), oldSteam.getFill());
        n.ventProduct("HELIUM4", oldProducts.getFill());
        n.setEnergy(n.energy() + oldPower);
        oldWater.setFill(0);
        oldLube.setFill(0);
        oldSteam.setFill(0);
        oldProducts.setFill(0);
        oldPower = 0;
        migrated = true;
        dirty();
    }

    boolean isolated() {
        return world == null || !world.isRemote && network() == null;
    }

    FluidTankNTM water() {
        StfrResourceNetwork n = network();
        return n == null ? oldWater : n.water();
    }

    FluidTankNTM lube() {
        StfrResourceNetwork n = network();
        return n == null ? oldLube : n.lubricant();
    }

    FluidTankNTM steam() {
        StfrResourceNetwork n = network();
        return n == null ? oldSteam : n.steam();
    }

    FluidTankNTM[] productTanks() {
        StfrResourceNetwork n = network();
        return n == null ? new FluidTankNTM[]{oldProducts} : n.products().outlets();
    }

    // Client-side pipe models cannot query the server's reactor network.
    private final Set<String> pipeTypes = new HashSet<>();
    private FluidTankNTM lastCold;
    private FluidTankNTM[] lastProducts;

    private void syncPipeTypes(StfrResourceNetwork n) {
        FluidTankNTM cold = n == null ? null : n.secondaryCold();
        FluidTankNTM[] outputs = n == null ? null : n.products().outlets();
        if (cold == lastCold && outputs == lastProducts)
            return;
        lastCold = cold;
        lastProducts = outputs;
        pipeTypes.clear();
        if (outputs != null)
            for (FluidTankNTM tank : outputs)
                pipeTypes.add(tank.getTankType().getName());
        if (cold != null) {
            pipeTypes.add(cold.getTankType().getName());
            pipeTypes.add(n.secondaryHot().getTankType().getName());
        }
        var state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 2);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = super.writeToNBT(new NBTTagCompound());
        NBTTagList types = new NBTTagList();
        for (String name : pipeTypes)
            types.appendTag(new NBTTagString(name));
        tag.setTag("pipeTypes", types);
        return tag;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        pipeTypes.clear();
        NBTTagList types = tag.getTagList("pipeTypes", 8);
        for (int i = 0; i < types.tagCount(); i++)
            pipeTypes.add(types.getStringTagAt(i));
        if (world == null)
            return;
        for (EnumFacing side : EnumFacing.values()) {
            BlockPos neighbor = pos.offset(side);
            if (world.isBlockLoaded(neighbor) && world.getTileEntity(neighbor) instanceof ICachedPipeConnections pipe)
                pipe.invalidateConnectionCache();
        }
        world.markBlockRangeForRenderUpdate(pos.add(-1, -1, -1), pos.add(1, 1, 1));
    }

    @Override
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
        handleUpdateTag(packet.getNbtCompound());
    }

    FluidTankNTM yaronite() {
        StfrResourceNetwork n = network();
        return n == null ? null : n.yaronite();
    }

    public String selectCoolant(FluidType fluid) {
        StfrResourceNetwork n = network();
        StfrReactor r = reactor();
        if (n == null || r == null)
            return "disconnected";
        String result = n.cooling().select(fluid, r.runState() == StfrReactor.RunState.OFFLINE);
        if ("selected".equals(result))
            dirty();
        return result;
    }

    FluidTankNTM secondaryCold() {
        StfrResourceNetwork n = network();
        return n == null ? null : n.secondaryCold();
    }

    FluidTankNTM secondaryInput() {
        StfrResourceNetwork n = network();
        return n != null && n.cooling().accepts() ? n.secondaryCold() : null;
    }

    FluidTankNTM secondaryHot() {
        StfrResourceNetwork n = network();
        return n == null ? null : n.secondaryHot();
    }

    void dirty() {
        markDirty();
        if (world != null && !world.isRemote)
            StfrManager.get(world).markDirty();
    }

    boolean steamOutputAllowed() {
        StfrReactor r = reactor();
        return r == null || !r.catastrophic();
    }

    private final IFluidHandler forgeFluids = new PortFluidHandler(this);

    @Override
    public void update() {
        if (world == null || world.isRemote)
            return;
        Decision decision = access();
        syncPipeTypes(decision.network());
        if (decision.network() != null) {
            connectNeighbours(decision);
            if (world.getTotalWorldTime() % 20 == 0)
                StfrManager.get(world).markDirty();
        }
        if (decision.reactor() == null && (world.getTotalWorldTime() + pos.toLong()) % 100 == 0)
            discoverReactor();
    }

    private void connectNeighbours(Decision decision) {
        StfrResourceNetwork network = decision.network();
        StfrReactor reactor = decision.reactor();
        FluidTankNTM input = network.cooling().accepts() ? network.secondaryCold() : null;
        FluidTankNTM hot = network.secondaryHot();
        FluidTankNTM[] products = network.products().outlets();
        boolean providePower = reactor.runState() == StfrReactor.RunState.ONLINE && !reactor.destabilizerAcceptsPower();
        for (EnumFacing side : EnumFacing.VALUES) {
            if (!decision.version().valid())
                return;
            BlockPos neighbour = pos.offset(side);
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            if (input != null)
                trySubscribe(input.getTankType(), world, neighbour, direction);
            if (hot != null)
                tryProvide(hot, world, neighbour, direction);
            trySubscribe(Fluids.WATER, world, neighbour, direction);
            trySubscribe(Fluids.LUBRICANT, world, neighbour, direction);
            if (!reactor.catastrophic())
                tryProvide(network.steam(), world, neighbour, direction);
            for (FluidTankNTM tank : products)
                if (tank.getFill() > 0)
                    tryProvide(tank, world, neighbour, direction);
            tryProvide(network.yaronite(), world, neighbour, direction);
            if (providePower)
                tryProvide(world, neighbour, direction);
            else
                trySubscribe(world, neighbour, direction);
        }
    }

    private void discoverReactor() {
        StfrManager manager = StfrManager.get(world);
        for (BlockPos local : StfrPortLayout.mounts()) {
            BlockPos center = pos.subtract(local.subtract(StfrStructureTemplate.CENTER));
            if (manager.get(center) != null)
                return;
            BlockPos origin = center.subtract(StfrStructureTemplate.CENTER);
            if (world.isAreaLoaded(origin, origin.add(28, 28, 28))
                    && StfrStructureValidator.inspect(world, center).workingTurbines >= 2) {
                manager.getOrCreate(center).tick(world);
                return;
            }
        }
    }

    @Override
    public boolean canConnect(FluidType type, ForgeDirection direction) {
        if (type == null || direction == ForgeDirection.UNKNOWN || isolated())
            return false;
        if (type == Fluids.WATER || type == Fluids.STEAM || type == Fluids.LUBRICANT || type == Fluids.HELIUM4
                || type == StfrFluids.YARONITE)
            return true;
        if (world.isRemote)
            return pipeTypes.contains(type.getName());
        for (FluidTankNTM tank : productTanks())
            if (type == tank.getTankType())
                return true;
        return secondaryCold() != null
                && (type == secondaryCold().getTankType() || type == secondaryHot().getTankType());
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
                ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(forgeFluids)
                : super.getCapability(capability, facing);
    }

    @Override
    public void onChunkUnload() {
        accessCache.clear();
        super.onChunkUnload();
    }

    @Override
    public boolean isLoaded() {
        return world != null && world.isBlockLoaded(pos);
    }

    private static final FluidTankNTM[] NO_TANKS = new FluidTankNTM[0];

    @Override
    public FluidTankNTM[] getAllTanks() {
        return isolated()
                ? new FluidTankNTM[0]
                : withProducts(water(), lube(), steam(), yaronite(), secondaryCold(), secondaryHot());
    }

    @Override
    public FluidTankNTM[] getReceivingTanks() {
        StfrResourceNetwork n = network();
        if (n == null)
            return world != null && world.isRemote ? new FluidTankNTM[]{oldWater, oldLube} : NO_TANKS;
        FluidTankNTM input = n.cooling().accepts() ? n.secondaryCold() : null;
        return input == null
                ? new FluidTankNTM[]{n.water(), n.lubricant()}
                : new FluidTankNTM[]{n.water(), n.lubricant(), input};
    }

    @Override
    public FluidTankNTM[] getSendingTanks() {
        Decision decision = access();
        StfrResourceNetwork n = decision.network();
        if (n == null)
            return world != null && world.isRemote ? new FluidTankNTM[]{oldSteam, oldProducts} : NO_TANKS;
        FluidTankNTM[] products = n.products().outlets();
        FluidTankNTM hot = n.secondaryHot();
        boolean steam = !decision.reactor().catastrophic();
        FluidTankNTM[] result = new FluidTankNTM[products.length + (steam ? 1 : 0) + 1 + (hot != null ? 1 : 0)];
        int offset = 0;
        if (steam)
            result[offset++] = n.steam();
        System.arraycopy(products, 0, result, offset, products.length);
        offset += products.length;
        result[offset++] = n.yaronite();
        if (hot != null)
            result[offset] = hot;
        return result;
    }

    private FluidTankNTM[] withProducts(FluidTankNTM... other) {
        FluidTankNTM[] products = productTanks();
        FluidTankNTM[] result = new FluidTankNTM[products.length + other.length];
        int count = 0;
        if (other[0] != null)
            result[count++] = other[0];
        System.arraycopy(products, 0, result, count, products.length);
        count += products.length;
        for (int i = 1; i < other.length; i++)
            if (other[i] != null)
                result[count++] = other[i];
        return count == result.length ? result : Arrays.copyOf(result, count);
    }

    @Override
    public long getPower() {
        if (isolated())
            return 0;
        StfrResourceNetwork n = network();
        return n == null ? oldPower : n.energy();
    }

    @Override
    public void setPower(long value) {
        StfrResourceNetwork n = network();
        if (isolated())
            return;
        StfrReactor reactor = reactor();
        if (reactor != null && reactor.energyLocked())
            return;
        if (n != null)
            n.setEnergy(value);
        else if (reactor() == null)
            oldPower = Math.max(0, Math.min(getMaxPower(), value));
        dirty();
    }

    @Override
    public long transferPower(long amount, boolean simulate) {
        if (isolated())
            return amount;
        return IEnergyReceiverMK2.super.transferPower(amount, simulate);
    }

    @Override
    public long getReceiverSpeed() {
        return isolated() ? 0 : getMaxPower();
    }

    @Override
    public long getMaxPower() {
        if (isolated())
            return 0;
        StfrResourceNetwork n = network();
        return n == null ? StfrResourceNetwork.STARTUP_ENERGY_CAPACITY : n.energyCapacity();
    }

    @Override
    public long getProviderSpeed() {
        StfrResourceNetwork n = network();
        return n == null ? 0 : n.outputBudget();
    }

    @Override
    public boolean allowDirectProvision() {
        if (isolated())
            return false;
        StfrReactor reactor = reactor();
        return reactor == null || reactor.runState() != StfrReactor.RunState.ONLINE
                || reactor.destabilizerAcceptsPower();
    }

    @Override
    public void usePower(long amount) {
        StfrResourceNetwork n = network();
        if (n != null)
            n.useOutput(amount);
        dirty();
    }

    public int waterAmount() {
        return isolated() ? 0 : water().getFill();
    }

    public int steamAmount() {
        return isolated() ? 0 : steam().getFill();
    }

    public int steamSpace() {
        return isolated() ? 0 : steam().getMaxFill() - steam().getFill();
    }

    public int productsAmount() {
        return isolated() || network() == null ? 0 : network().products().amount();
    }

    public int productsSpace() {
        return isolated() || network() == null ? 0 : network().productRoom();
    }

    public int lubricantAmount() {
        return isolated() ? 0 : lube().getFill();
    }

    public int takeWater(int amount) {
        return take(water(), amount);
    }

    public int takeLubricant(int amount) {
        return take(lube(), amount);
    }

    public int addSteam(int amount) {
        return add(steam(), amount);
    }

    public int addProducts(int amount) {
        if (isolated() || network() == null)
            return 0;
        int moved = network().produceHelium(amount);
        if (moved > 0)
            dirty();
        return moved;
    }

    private int take(FluidTankNTM tank, int amount) {
        if (isolated())
            return 0;
        int n = Math.min(Math.max(0, amount), tank.getFill());
        if (n > 0) {
            tank.setFill(tank.getFill() - n);
            dirty();
        }
        return n;
    }

    private int add(FluidTankNTM tank, int amount) {
        if (isolated())
            return 0;
        int n = Math.min(Math.max(0, amount), tank.getMaxFill() - tank.getFill());
        if (n > 0) {
            tank.setFill(tank.getFill() + n);
            dirty();
        }
        return n;
    }

    public long takePower(long amount) {
        if (isolated())
            return 0;
        long n = Math.min(Math.max(0, amount), getPower());
        setPower(getPower() - n);
        return n;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        oldWater.writeToNBT(tag, "stfrWater");
        oldLube.writeToNBT(tag, "stfrLubricant");
        oldSteam.writeToNBT(tag, "stfrSteam");
        oldProducts.writeToNBT(tag, "stfrProducts");
        tag.setLong("stfrPower", oldPower);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        accessCache.clear();
        oldWater.readFromNBT(tag, "stfrWater");
        oldLube.readFromNBT(tag, "stfrLubricant");
        oldSteam.readFromNBT(tag, "stfrSteam");
        oldProducts.readFromNBT(tag, "stfrProducts");
        oldWater.setTankType(Fluids.WATER);
        oldLube.setTankType(Fluids.LUBRICANT);
        oldSteam.setTankType(Fluids.SUPERHOTSTEAM);
        oldProducts.setTankType(Fluids.HELIUM4);
        oldPower = Math.max(0, Math.min(StfrResourceNetwork.STARTUP_ENERGY_CAPACITY, tag.getLong("stfrPower")));
        migrated = false;
    }
}
