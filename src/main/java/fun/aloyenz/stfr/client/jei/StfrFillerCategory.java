package fun.aloyenz.stfr.client.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.handler.jei.JEIGenericRecipeHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.machine.ItemFluidIcon;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.item.fuel.ItemFuelCapsule;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.reactor.fuel.StfrFluids;

final class StfrFillerCategory extends JEIGenericRecipeHandler {

    private final IDrawable icon;
    private final boolean magnetic;
    private final ItemStack machine;
    private final String uid;

    StfrFillerCategory(IGuiHelper helper, boolean magnetic) {
        super(helper, magnetic ? StfrJeiPlugin.MAGNETIC_FILLER : StfrJeiPlugin.FILLER,
                magnetic ? "jei.hbmstfr.magnetic_capsule_filler" : "jei.hbmstfr.capsule_filler",
                new StfrDisplayRecipes(),
                new ItemStack(magnetic ? STFRBlocks.MAGNETIC_CAPSULE_FILLER : STFRBlocks.CAPSULE_FILLER));
        this.magnetic = magnetic;
        uid = magnetic ? StfrJeiPlugin.MAGNETIC_FILLER : StfrJeiPlugin.FILLER;
        machine = new ItemStack(magnetic ? STFRBlocks.MAGNETIC_CAPSULE_FILLER : STFRBlocks.CAPSULE_FILLER);
        icon = helper.createDrawableIngredient(machine);
        recipes.clear();
        for (FluidType fluid : StfrCapsuleFluids.fuelsAndWater()) {
            if (fluid == null || fluid.getFF() == null || !magnetic && StfrCapsuleFluids.isAntimatter(fluid))
                continue;
            for (Item capsule : new Item[]{STFRItems.FUEL_CAPSULE, STFRItems.MAGNETIC_FUEL_CAPSULE}) {
                if (capsule == STFRItems.FUEL_CAPSULE && StfrCapsuleFluids.isAntimatter(fluid))
                    continue;
                add(fluid, capsule, !magnetic && fluid == Fluids.WATER ? StfrFluids.LIQUID_NITROGEN : null);
                if (!magnetic && fluid == Fluids.WATER && StfrFluids.spaceNitrogen() != null)
                    add(fluid, capsule, StfrFluids.spaceNitrogen());
            }
        }
    }

    private void add(FluidType fluid, Item capsule, FluidType nitrogen) {
        ItemStack filled = new ItemStack(capsule);
        int amount = magnetic ? 16_000 : ItemFuelCapsule.getCapacity(filled);
        if (ItemFuelCapsule.fillInternal(filled, new FluidStack(fluid.getFF(), amount)) <= 0)
            return;
        List<List<ItemStack>> inputs = new ArrayList<>();
        inputs.add(Collections.singletonList(new ItemStack(capsule)));
        inputs.add(Collections.singletonList(ItemFluidIcon.make(
                new com.hbm.inventory.fluid.FluidStack(fluid, amount, magnetic ? 0 : fluid == Fluids.WATER ? 1 : 5))));
        if (nitrogen != null)
            inputs.add(Collections.singletonList(
                    ItemFluidIcon.make(new com.hbm.inventory.fluid.FluidStack(nitrogen, amount / 10, 5))));
        recipes.add(new JeiGenericRecipe(
                new GenericRecipe(uid + "." + fluid.getName() + "." + capsule.getRegistryName()
                        + (nitrogen == null ? "" : "." + nitrogen.getName())).setup(amount / 1000, 0),
                inputs, Collections.singletonList(Collections.singletonList(filled)), new ItemStack[]{machine}, null, 0,
                0, 0));
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public String getModName() {
        return "HBM:STFR";
    }
}
