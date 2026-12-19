package fun.aloyenz.stfr.tile.fluid;

import com.hbm.api.fluidmk2.IFluidStandardTransceiverMK2;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.lib.ForgeDirection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fluids.FluidStack;

import fun.aloyenz.stfr.block.fluid.BlockCapsuleFiller;
import fun.aloyenz.stfr.block.fluid.BlockFuelSlot;
import fun.aloyenz.stfr.item.fuel.ItemFuelCapsule;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.reactor.fuel.StfrFluids;
import fun.aloyenz.stfr.sound.STFRSounds;

/** Shared six-way filler; the block selects pressurized or magnetic operation. */
public final class TileEntityCapsuleFiller extends TileEntity implements ITickable, IFluidStandardTransceiverMK2 {

    /** Legacy saved modes and their transfer rules. */
    public enum Mode {

        UNSELECTED,
        DEUTERIUM,
        WATER;

        public boolean accepts(FluidType type) {
            return this == WATER
                    ? type == Fluids.WATER || StfrFluids.isLiquidNitrogen(type)
                    : this == DEUTERIUM && type == Fluids.DEUTERIUM;
        }

        public int amount(int current, int capacity, int deuterium, int water, int nitrogen) {
            return this == WATER
                    ? StfrCapsuleFilling.waterAmount(current, capacity, water, nitrogen)
                    : this == DEUTERIUM ? StfrCapsuleFilling.amount(current, capacity, deuterium, deuterium) : 0;
        }
    }
    private final StfrCapsuleFillerTanks tanks = new StfrCapsuleFillerTanks(this);
    private FluidType selectedFluid;
    private boolean poweredLastTick;
    private boolean exploded;

    public boolean isMagnetic() {
        return world != null && world.getBlockState(pos).getBlock() instanceof BlockCapsuleFiller
                && ((BlockCapsuleFiller) world.getBlockState(pos).getBlock()).isMagnetic();
    }

    public boolean locksSlot(BlockPos slotPos) {
        return world != null && pos.offset(front()).equals(slotPos) && world.isBlockPowered(pos);
    }

    public void selectMode(EntityPlayer player, FluidType type) {
        if (world.isBlockPowered(pos)) {
            message(player, "mode_locked");
            return;
        }
        if (type == null || type == Fluids.NONE || type == Fluids.SCHRABIDIC || type == Fluids.BALEFIRE
                || StfrFluids.outputOnly(type.getName()) || !isMagnetic() && !StfrCapsuleFluids.supported(type)) {
            message(player, "unsupported");
            return;
        }
        selectedFluid = type;
        tanks.get(type);
        markDirty();
        IBlockState state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 3);
        message(player, "mode", new TextComponentTranslation(type.getConditionalName()));
    }

    private static void message(EntityPlayer player, String key, Object... args) {
        player.sendMessage(new TextComponentTranslation("message.hbmstfr.capsule_filler." + key, args));
    }

    public void sendStatus(EntityPlayer player) {
        if (selectedFluid == null) {
            message(player, "select_mode");
            return;
        }
        message(player, "mode", new TextComponentTranslation(selectedFluid.getConditionalName()));
        message(player, "buffers.fluid", tanks.get(selectedFluid).getFill(), StfrCapsuleFillerTanks.CAPACITY);
        if (needsNitrogen())
            message(player, "buffers.nitrogen", tanks.get(StfrFluids.LIQUID_NITROGEN).getFill());
        message(player, "status", capsuleAmount(), capsuleCapacity());
        message(player, "wait." + statusReason());
    }

    private String statusReason() {
        TileEntityFuelSlot slot = slot();
        if (slot == null || slot.getCapsule().isEmpty())
            return "no_capsule";
        if (slot.getPhase() != TileEntityFuelSlot.READY)
            return "moving";
        FluidStack contents = ItemFuelCapsule.getFluid(slot.getCapsule());
        if (contents != null && contents.amount > 0 && contents.getFluid() != selectedFluid.getFF())
            return "wrong_fluid";
        if (capsuleAmount() >= capsuleCapacity())
            return "full";
        if (!world.isBlockPowered(pos))
            return "redstone";
        if (!slot.isLocked())
            return "moving";
        if (tanks.get(selectedFluid).getFill() == 0)
            return "fluid";
        if (needsNitrogen() && tanks.get(StfrFluids.LIQUID_NITROGEN).getFill() == 0)
            return "nitrogen";
        return "filling";
    }

    private boolean needsNitrogen() {
        return !isMagnetic() && selectedFluid == Fluids.WATER;
    }

    private boolean accepts(FluidType type) {
        return type != null && (type == selectedFluid || needsNitrogen() && StfrFluids.isLiquidNitrogen(type));
    }

    private EnumFacing front() {
        IBlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof BlockCapsuleFiller
                ? state.getValue(BlockCapsuleFiller.FACING)
                : EnumFacing.NORTH;
    }

    private TileEntityFuelSlot slot() {
        EnumFacing front = front();
        BlockPos target = pos.offset(front);
        if (!world.isBlockLoaded(target))
            return null;
        IBlockState state = world.getBlockState(target);
        if (!(state.getBlock() instanceof BlockFuelSlot) || state.getValue(BlockFuelSlot.FACING) != front.getOpposite())
            return null;
        TileEntity tile = world.getTileEntity(target);
        return tile instanceof TileEntityFuelSlot ? (TileEntityFuelSlot) tile : null;
    }

    public int capsuleAmount() {
        TileEntityFuelSlot slot = world == null ? null : slot();
        FluidStack fluid = slot == null ? null : ItemFuelCapsule.getFluid(slot.getCapsule());
        return fluid == null ? 0 : fluid.amount;
    }

    public boolean hasCapsule() {
        return world != null && slot() != null && !slot().getCapsule().isEmpty();
    }

    public int capsuleCapacity() {
        TileEntityFuelSlot slot = world == null ? null : slot();
        int capacity = slot == null ? ItemFuelCapsule.CAPACITY : ItemFuelCapsule.getCapacity(slot.getCapsule());
        return StfrCapsuleFilling.capacity(isMagnetic(), capacity);
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || exploded)
            return;
        for (EnumFacing side : EnumFacing.VALUES) {
            if (side.getAxis() == front().getAxis())
                continue;
            BlockPos neighbour = pos.offset(side);
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            if (selectedFluid != null)
                trySubscribe(selectedFluid, world, neighbour, direction);
            if (needsNitrogen()) {
                trySubscribe(StfrFluids.LIQUID_NITROGEN, world, neighbour, direction);
                FluidType space = StfrFluids.spaceNitrogen();
                if (space != null)
                    trySubscribe(space, world, neighbour, direction);
            }
            // A wrong pipe is dangerous even while another filling mode is selected.
            if (!isMagnetic()) {
                trySubscribe(Fluids.AMAT, world, neighbour, direction);
                trySubscribe(Fluids.ASCHRAB, world, neighbour, direction);
            }
        }
        TileEntityFuelSlot slot = slot();
        boolean powered = world.isBlockPowered(pos);
        if (powered && slot != null)
            slot.lockForFilling();
        if (powered && !poweredLastTick && slot != null && !slot.getCapsule().isEmpty())
            world.playSound(null, pos, STFRSounds.CAPSULE_FILLER, SoundCategory.BLOCKS, .7F, 2F);
        if (poweredLastTick != powered) {
            poweredLastTick = powered;
            markDirty();
        }
        if (selectedFluid == null || !powered || slot == null || !slot.isLocked()
                || slot.getPhase() != TileEntityFuelSlot.READY)
            return;
        FluidTankNTM source = tanks.get(selectedFluid);
        FluidStack contents = ItemFuelCapsule.getFluid(slot.getCapsule());
        int current = contents == null ? 0 : contents.amount;
        if (source.getFill() <= 0 || current >= capsuleCapacity())
            return;
        if (StfrCapsuleFilling.unsafe(isMagnetic(), ItemFuelCapsule.isMagnetic(slot.getCapsule()),
                StfrCapsuleFluids.isAntimatter(selectedFluid))) {
            explode(slot);
            return;
        }
        if (contents != null && contents.amount > 0 && contents.getFluid() != selectedFluid.getFF())
            return;
        int amount = needsNitrogen()
                ? StfrCapsuleFilling.waterAmount(current, capsuleCapacity(), source.getFill(),
                        tanks.get(StfrFluids.LIQUID_NITROGEN).getFill())
                : StfrCapsuleFilling.amount(current, capsuleCapacity(), source.getFill(), source.getFill());
        if (amount <= 0 || selectedFluid.getFF() == null)
            return;
        int moved = slot.fillCapsule(new FluidStack(selectedFluid.getFF(), amount));
        if (moved <= 0)
            return;
        source.setFill(source.getFill() - moved);
        if (needsNitrogen()) {
            FluidTankNTM nitrogen = tanks.get(StfrFluids.LIQUID_NITROGEN);
            nitrogen.setFill(nitrogen.getFill() - StfrCapsuleFilling.nitrogenCost(moved));
        }
        markDirty();
    }

    private void explode(TileEntityFuelSlot slot) {
        if (exploded)
            return;
        exploded = true;
        StfrCapsuleSafety.explode(world, pos, slot);
    }

    @Override
    public boolean canConnect(FluidType type, ForgeDirection direction) {
        EnumFacing side = direction.toEnumFacing();
        return world != null && side != null && side.getAxis() != front().getAxis()
                && (accepts(type) || !isMagnetic() && StfrCapsuleFluids.isAntimatter(type));
    }

    @Override
    public boolean isLoaded() {
        return world != null && !exploded && world.isBlockLoaded(pos);
    }

    @Override
    public FluidTankNTM[] getAllTanks() {
        return tanks.all();
    }

    @Override
    public FluidTankNTM[] getReceivingTanks() {
        if (selectedFluid == null)
            return new FluidTankNTM[0];
        return needsNitrogen()
                ? new FluidTankNTM[]{tanks.get(selectedFluid), tanks.get(StfrFluids.LIQUID_NITROGEN)}
                : new FluidTankNTM[]{tanks.get(selectedFluid)};
    }

    @Override
    public FluidTankNTM[] getSendingTanks() {
        return new FluidTankNTM[0];
    }

    @Override
    public long getDemand(FluidType type, int pressure) {
        if (exploded)
            return 0;
        if (!isMagnetic() && StfrCapsuleFluids.isAntimatter(type))
            return 1000;
        return accepts(type) ? IFluidStandardTransceiverMK2.super.getDemand(incoming(type), pressure) : 0;
    }

    @Override
    public int[] getReceivingPressureRange(FluidType type) {
        if (!isMagnetic() && StfrCapsuleFluids.isAntimatter(type))
            return new int[]{0, 5};
        return IFluidStandardTransceiverMK2.super.getReceivingPressureRange(incoming(type));
    }

    private FluidType incoming(FluidType type) {
        return needsNitrogen() ? canonical(type) : type;
    }

    static FluidType canonical(FluidType type) {
        return StfrFluids.isLiquidNitrogen(type) ? StfrFluids.LIQUID_NITROGEN : type;
    }

    @Override
    public long getReceiverSpeed(FluidType type, int pressure) {
        return !isMagnetic() && StfrFluids.isLiquidNitrogen(type) ? 100 : 1000;
    }

    @Override
    public long transferFluid(FluidType type, int pressure, long amount) {
        if (world == null || world.isRemote || exploded || amount <= 0)
            return amount;
        if (!isMagnetic() && StfrCapsuleFluids.isAntimatter(type)) {
            explode(slot());
            return amount - Math.min(1000, amount);
        }
        if (!accepts(type))
            return amount;
        long offered = Math.min(amount, getReceiverSpeed(type, pressure));
        long remaining = IFluidStandardTransceiverMK2.super.transferFluid(incoming(type), pressure, offered);
        if (remaining < offered)
            markDirty();
        return amount - offered + remaining;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tanks.write(tag);
        tag.setBoolean("poweredLastTick", poweredLastTick);
        if (selectedFluid != null)
            tag.setString("selectedFluid", selectedFluid.getName());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        selectedFluid = Fluids.fromName(StfrFluids.migrateFuel(tag.getString("selectedFluid")));
        if (!tag.hasKey("selectedFluid")) {
            String oldMode = tag.getString("fillMode");
            selectedFluid = "WATER".equals(oldMode)
                    ? Fluids.WATER
                    : "DEUTERIUM".equals(oldMode) ? Fluids.DEUTERIUM : null;
        }
        if (selectedFluid == Fluids.NONE)
            selectedFluid = null;
        tanks.read(tag);
        poweredLastTick = tag.getBoolean("poweredLastTick");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
        readFromNBT(packet.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos.add(-1, -1, -1), pos.add(1, 1, 1));
    }
}
