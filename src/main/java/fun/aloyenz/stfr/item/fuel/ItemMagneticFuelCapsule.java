package fun.aloyenz.stfr.item.fuel;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The internal self-charging supply powers containment without external charging. */
public final class ItemMagneticFuelCapsule extends ItemFuelCapsule {

    public static final int MAGNETIC_CAPACITY = 16_000;
    public ItemMagneticFuelCapsule() {
        super("magnetic_fuel_capsule", MAGNETIC_CAPACITY);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        super.addInformation(stack, world, tooltip, flag);
        tooltip.add(TextFormatting.AQUA + I18n.format("tooltip.hbmstfr.magnetic_fuel_capsule.containment"));
    }
}
