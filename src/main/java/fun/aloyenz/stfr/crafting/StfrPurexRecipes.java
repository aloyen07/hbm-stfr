package fun.aloyenz.stfr.crafting;

import com.hbm.inventory.fluid.FluidStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.PUREXRecipe;
import com.hbm.inventory.recipes.PUREXRecipes;
import com.hbm.items.ModItems;
import net.minecraft.item.ItemStack;

import fun.aloyenz.stfr.reactor.fuel.StfrFluids;

/** Independent STFR overrides, published to the native PUREX recipe and JEI table. */
final class StfrPurexRecipes extends PUREXRecipes {

    static final StfrPurexRecipes TABLE = new StfrPurexRecipes();

    @Override
    public String getFileName() {
        return "stfrPUREX.json";
    }

    @Override
    public String getComment() {
        return "STFR residue processing. Recipe names start with purex.stfr.";
    }

    @Override
    public void registerDefaults() {
        recovery("balefire_residue", StfrFluids.BALEFIRE_RESIDUE, new ItemStack(ModItems.powder_balefire),
                new ItemStack(ModItems.fallout, 3));
        recovery("schrab_residue", StfrFluids.SCHRAB_RESIDUE, new ItemStack(ModItems.nugget_schrabidium, 4),
                new ItemStack(ModItems.nugget_solinium), new ItemStack(ModItems.fallout, 2));
    }

    private void recovery(String id, FluidType residue, ItemStack... items) {
        PUREXRecipe recipe = new PUREXRecipe("purex.stfr." + id);
        recipe.setup(600, 2500)
                .inputFluids(new FluidStack(residue, 1000), new FluidStack(Fluids.RADIOSOLVENT, 150),
                        new FluidStack(Fluids.SOLVENT, 1000))
                .outputItems(items).outputFluids(new FluidStack(Fluids.HELIUM4, 1250));
        register(recipe);
    }

    @Override
    public void register(PUREXRecipe recipe) {
        if (!recipe.getInternalName().startsWith("purex.stfr."))
            throw new IllegalArgumentException("STFR PUREX recipe name must start with purex.stfr.");
        super.register(recipe);
        PUREXRecipes.INSTANCE.register(recipe);
    }

    @Override
    public void deleteRecipes() {
        for (PUREXRecipe recipe : recipeOrderedList)
            PUREXRecipes.INSTANCE.removeRecipeByName(recipe.getInternalName());
        super.deleteRecipes();
    }
}
