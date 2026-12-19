package fun.aloyenz.stfr.crafting;

import static com.hbm.inventory.OreDictManager.*;
import static com.hbm.items.ItemEnums.EnumCircuitType.*;
import static fun.aloyenz.stfr.block.STFRBlocks.*;
import static fun.aloyenz.stfr.item.STFRItems.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.FluidStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.PrecAssRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ItemEnums.EnumCircuitType;
import com.hbm.items.ModItems;
import net.minecraft.block.Block;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import fun.aloyenz.stfr.reactor.fuel.StfrFluids;

/** Register after HBM has rebuilt its machine recipe tables in postInit. */
public final class StfrCrafting {

    private StfrCrafting() {
    }

    public static List<GenericRecipe> recipes() {
        List<GenericRecipe> all = new ArrayList<>(StfrMachineRecipes.ASSEMBLY.recipeOrderedList);
        all.addAll(StfrMachineRecipes.CHEMICAL.recipeOrderedList);
        all.addAll(StfrMachineRecipes.FUSION_FUELS.recipeOrderedList);
        all.addAll(StfrPurexRecipes.TABLE.recipeOrderedList);
        return Collections.unmodifiableList(all);
    }

    static AStack ore(String key, int count) {
        return new OreDictStack(key, count);
    }

    static AStack part(Item item, int count) {
        return new ComparableStack(item, count);
    }

    static AStack part(Block block, int count) {
        return new ComparableStack(block, count);
    }

    static AStack part(Block block, int count, Enum<?> variant) {
        return new ComparableStack(new ItemStack(block, count, variant.ordinal()));
    }

    static AStack coil(int count, int meta) {
        return new ComparableStack(new ItemStack(ModBlocks.fusion_component, count, meta));
    }

    static AStack circuit(EnumCircuitType type, int count) {
        return new ComparableStack(ModItems.circuit, count, type);
    }

    static GenericRecipe assembly(ItemStack out, int seconds, long power, AStack... in) {
        GenericRecipe recipe = new GenericRecipe("ass.stfr." + out.getItem().getRegistryName().getPath())
                .setup(seconds * 20, power).inputItems(in).outputItems(out)
                .setPools528(GenericRecipes.POOL_PREFIX_528 + "tcalloy");
        if (in.length > AssemblyMachineRecipes.INSTANCE.inputItemLimit())
            throw new IllegalArgumentException("Too many STFR inputs");
        StfrMachineRecipes.ASSEMBLY.register(recipe);
        return recipe;
    }

    static GenericRecipe assembly(Block out, int seconds, long power, AStack... in) {
        return assembly(new ItemStack(out), seconds, power, in);
    }

    static GenericRecipe assembly(Item out, int seconds, long power, AStack... in) {
        return assembly(new ItemStack(out), seconds, power, in);
    }

    static void ion(GenericRecipe recipe, int amount) {
        recipe.inputFluids(new FluidStack(Fluids.IONGEL, amount));
        if (GeneralConfig.enable528) {
            String old = GenericRecipes.POOL_PREFIX_528 + "tcalloy";
            GenericRecipes.blueprintPools.get(old).remove(recipe.getInternalName());
            recipe.setPools528(GenericRecipes.POOL_PREFIX_528 + "chip_quantum");
        }
    }

    public static void register() {
        StfrRecipeLoader.initialize(StfrMachineRecipes.ASSEMBLY);
        StfrRecipeLoader.initialize(StfrMachineRecipes.CHEMICAL);
        StfrRecipeLoader.initialize(StfrMachineRecipes.FUSION_FUELS);
        StfrRecipeLoader.initialize(StfrPurexRecipes.TABLE);
        StfrRecipeLoader.initialize(StfrManualRecipes.INSTANCE);
        PrecAssRecipes.INSTANCE.register(new GenericRecipe("precass.stfr.operator_book_mk2")
                .setup(400, 5000).inputItems(part(OPERATOR_BOOK, 1), part(Items.PAPER, 4),
                        part(ModItems.plate_polymer, 2), circuit(ADVANCED, 1))
                .outputItems(new ItemStack(OPERATOR_BOOK_MK2)));
        HbmDarkFusionCrafting.disableMachineRecipes();
        validate();
    }

    static void registerFusionFuels() {
        StfrMachineRecipes.FUSION_FUELS.register(new GenericRecipe("chem.stfr.balefire_fuel").setup(200, 50_000)
                .inputItems(part(ModItems.powder_balefire, 4))
                .inputFluids(new FluidStack(Fluids.DEUTERIUM, 1000), new FluidStack(Fluids.TRITIUM, 500))
                .outputFluids(new FluidStack(StfrFluids.BALEFIRE_FUEL, 1000)));
        StfrMachineRecipes.FUSION_FUELS.register(new GenericRecipe("chem.stfr.schrabidium_fuel").setup(400, 100_000)
                .inputItems(part(ModItems.powder_schrabidium, 2))
                .inputFluids(new FluidStack(Fluids.DEUTERIUM, 1000), new FluidStack(Fluids.HELIUM3, 500))
                .outputFluids(new FluidStack(StfrFluids.SCHRABIDIUM_FUEL, 1000)));
    }

    static void registerDefaults(boolean chemical) {
        if (chemical) {
            StfrMachineRecipes.CHEMICAL.register(new GenericRecipe("chem.stfr.liquid_nitrogen").setup(400, 4000)
                    .inputFluids(new FluidStack(Fluids.AIR, 10_000))
                    .outputFluids(new FluidStack(StfrFluids.LIQUID_NITROGEN, 8000)));
            GenericRecipe coating = new GenericRecipe("chem.stfr.euphemium_coated_electrode").setup(1200, 8000)
                    .inputItems(part(SCHRABIDATE_ELECTRODE, 1), part(ModItems.powder_euphemium, 2),
                            part(ModItems.plate_polymer, 4))
                    .inputFluids(new FluidStack(Fluids.IONGEL, 1000))
                    .outputItems(new ItemStack(EUPHEMIUM_COATED_ELECTRODE))
                    .setPools528(GenericRecipes.POOL_PREFIX_528 + "chip_quantum");
            StfrMachineRecipes.CHEMICAL.register(coating);
            return;
        }
        StfrComponentRecipes.register();
        StfrDeviceRecipes.register();
    }

    private static void validate() {
        // Fail early if an HBM version lacks a required material shape.
        List<String> missing = new ArrayList<>();
        for (GenericRecipe recipe : recipes()) {
            // A fluid-only recipe has no item array in HBM's GenericRecipe.
            if (recipe.inputItem == null)
                continue;
            for (AStack input : recipe.inputItem)
                if (input.extractForJEI().isEmpty())
                    missing.add(recipe.getInternalName() + ": " + input);
        }
        if (!missing.isEmpty())
            throw new IllegalStateException("Missing STFR ingredients: " + missing);
    }
}
