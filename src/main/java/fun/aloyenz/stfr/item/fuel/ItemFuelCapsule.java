package fun.aloyenz.stfr.item.fuel;

import java.util.List;

import javax.annotation.Nullable;

import com.hbm.inventory.fluid.FluidType;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.sound.STFRSounds;

/** Portable 100-bucket fuel capsule. Fluid identity and fill grade live on the stack. */
public class ItemFuelCapsule extends Item {

    public static final int CAPACITY = 100_000;
    private static final String TAG_TYPE = "stfrFillType";
    private static final String TAG_GRADE = "stfrFillGrade";

    private final int capacity;

    public ItemFuelCapsule() {
        this("fuel_capsule", CAPACITY);
    }

    protected ItemFuelCapsule(String name, int capacity) {
        this.capacity = capacity;
        setRegistryName(Tags.MODID, name);
        setTranslationKey(Tags.MODID + "." + name);
        setMaxStackSize(1);
        setHasSubtypes(true);
    }

    public static boolean isOpen(ItemStack stack) {
        return (stack.getMetadata() & 1) != 0;
    }

    static boolean tryLatch(ItemStack stack, int roll) {
        boolean open = isOpen(stack);
        if (!open && roll != 0)
            return false;
        stack.setItemDamage(open ? 0 : 1);
        return true;
    }

    private EnumActionResult useLatch(World world, EntityPlayer player, EnumHand hand) {
        if (!player.isSneaking())
            return EnumActionResult.PASS;
        if (!world.isRemote) {
            ItemStack stack = player.getHeldItem(hand);
            boolean changed = tryLatch(stack, world.rand.nextInt(5));
            world.playSound(null, player.posX, player.posY, player.posZ,
                    isOpen(stack) ? STFRSounds.CLACK_IN : STFRSounds.CLACK_OUT, SoundCategory.PLAYERS,
                    changed ? 1F : .28F, changed ? 1F : 1.35F);
        }
        // Consume failed attempts too, so one click cannot roll again against the block.
        return EnumActionResult.SUCCESS;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        return new ActionResult<>(useLatch(world, player, hand), player.getHeldItem(hand));
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX,
            float hitY, float hitZ, EnumHand hand) {
        return useLatch(world, player, hand);
    }

    @Override
    public boolean updateItemStackNBT(NBTTagCompound stack) {
        return migrateContents(stack.hasKey("tag", 10) ? stack.getCompoundTag("tag") : stack);
    }

    public static boolean migrateContents(NBTTagCompound tag) {
        NBTTagCompound contents = tag.getCompoundTag(FluidHandlerItemStack.FLUID_NBT_KEY);
        String old = contents.getString("FluidName");
        String replacement = switch (old) {
            case "balefire" -> "stfr_balefire_fuel";
            case "schrabidic" -> "stfr_schrabidium_fuel";
            default -> null;
        };
        if (replacement == null)
            return false;
        contents.setString("FluidName", replacement);
        if (!tag.hasKey("hbmstfr", 10))
            tag.setTag("hbmstfr", new NBTTagCompound());
        tag.getCompoundTag("hbmstfr").setString(TAG_TYPE, replacement);
        return true;
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable NBTTagCompound nbt) {
        // Some loaders restore the stack tag without running the vanilla item update hook.
        if (stack.hasTagCompound())
            migrateContents(stack.getTagCompound());
        return new CapsuleFluidHandler(stack);
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (isInCreativeTab(tab)) {
            items.add(new ItemStack(this));
            for (FluidType type : StfrCapsuleFluids.fuelsAndWater()) {
                if (type == null || type.getFF() == null
                        || !isMagnetic(new ItemStack(this)) && StfrCapsuleFluids.isAntimatter(type))
                    continue;
                ItemStack filled = new ItemStack(this);
                fillInternal(filled, new FluidStack(type.getFF(), capacity));
                items.add(filled);
            }
        }
    }

    /** Machine-only filling path. Public fluid capabilities remain drain-only. */
    public static int fillInternal(ItemStack stack, FluidStack fluid) {
        IFluidHandlerItem handler = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        return handler instanceof CapsuleFluidHandler ? ((CapsuleFluidHandler) handler).fillFromMachine(fluid) : 0;
    }

    @Override
    public int getMetadata(int damage) {
        return damage & 1;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        FluidStack fluid = getFluid(stack);
        return fluid != null && fluid.amount > 0 && fluid.amount < getCapacity(stack);
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        FluidStack fluid = getFluid(stack);
        return fluid == null ? 1D : 1D - Math.min(1D, (double) fluid.amount / getCapacity(stack));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        if (isOpen(stack))
            tooltip.add(TextFormatting.GOLD + I18n.format("tooltip.hbmstfr.fuel_capsule.open"));
        FluidStack fluid = getFluid(stack);
        if (fluid == null || fluid.amount <= 0) {
            tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.hbmstfr.fuel_capsule.empty"));
        } else {
            tooltip.add(TextFormatting.BLUE + fluid.getLocalizedName());
            tooltip.add(TextFormatting.GRAY + String.format("%,d / %,d mB", fluid.amount, getCapacity(stack)));
        }
        tooltip.add(
                TextFormatting.DARK_GRAY + I18n.format("tooltip.hbmstfr.fuel_capsule.grade", getFillGrade(stack), 5));
    }

    @Nullable
    public static FluidStack getFluid(ItemStack stack) {
        if (!stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null))
            return null;
        IFluidHandlerItem handler = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null || handler.getTankProperties().length == 0)
            return null;
        return handler.getTankProperties()[0].getContents();
    }

    public static int getCapacity(ItemStack stack) {
        return stack.getItem() instanceof ItemFuelCapsule ? ((ItemFuelCapsule) stack.getItem()).capacity : CAPACITY;
    }

    public static boolean isMagnetic(ItemStack stack) {
        return stack.getItem() instanceof ItemMagneticFuelCapsule;
    }

    public static int getFillGrade(ItemStack stack) {
        NBTTagCompound tag = stack.getSubCompound("hbmstfr");
        return tag == null ? 0 : tag.getByte(TAG_GRADE) & 255;
    }

    public static String getFillType(ItemStack stack) {
        NBTTagCompound tag = stack.getSubCompound("hbmstfr");
        return tag == null ? "empty" : tag.getString(TAG_TYPE);
    }

    private static final class CapsuleFluidHandler extends FluidHandlerItemStack {

        private CapsuleFluidHandler(ItemStack container) {
            super(container, getCapacity(container));
        }

        @Override
        public int fill(@Nullable FluidStack resource, boolean doFill) {
            return 0;
        }

        private int fillFromMachine(@Nullable FluidStack resource) {
            if (resource != null) {
                String name = resource.getFluid().getName();
                if (name.equals("balefire") || name.equals("schrabidic") || name.equals("stfr_balefire_residue")
                        || name.equals("stfr_schrab_residue"))
                    return 0;
            }
            if (resource != null && StfrCapsuleFluids.isAntimatter(resource.getFluid()) && !isMagnetic(container))
                return 0;
            return super.fill(resource, true);
        }

        @Override
        protected void setFluid(@Nullable FluidStack fluid) {
            super.setFluid(fluid);
            NBTTagCompound tag = container.getOrCreateSubCompound("hbmstfr");
            if (fluid == null || fluid.amount <= 0) {
                tag.setString(TAG_TYPE, "empty");
                tag.setByte(TAG_GRADE, (byte) 0);
            } else {
                tag.setString(TAG_TYPE, fluid.getFluid().getName());
                tag.setByte(TAG_GRADE, (byte) Math.min(5, (fluid.amount * 5 + capacity - 1) / capacity));
            }
        }
    }
}
