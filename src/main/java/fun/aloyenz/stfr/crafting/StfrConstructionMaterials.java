package fun.aloyenz.stfr.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.generic.BlockMeta;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.util.ItemStackUtil;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import fun.aloyenz.stfr.structure.StfrStructureTemplate;

/** A construction bill derived from the reference structure and placed-block conversions. */
public final class StfrConstructionMaterials {

    private StfrConstructionMaterials() {
    }

    public static List<List<ItemStack>> ingredients() {
        Map<String, Entry> totals = calculate(null);
        List<List<ItemStack>> result = new ArrayList<>();
        for (Entry entry : totals.values()) {
            List<ItemStack> alternatives = new ArrayList<>();
            for (ItemStack variant : entry.variants) {
                ItemStack display = variant.copy();
                display.setCount(Math.toIntExact(entry.count));
                ItemStackUtil.addStackSizeLabel(display);
                alternatives.add(display);
            }
            result.add(Collections.unmodifiableList(alternatives));
        }
        return Collections.unmodifiableList(result);
    }

    public interface Visitor {

        void part(StfrStructureTemplate.Cell cell, ItemStack stack, List<StfrManualRecipes.ManualRecipe> steps);

        void material(String id, ItemStack stack, int count, Set<BlockPos> positions);
    }

    public static void describe(Visitor visitor) {
        calculate(visitor).forEach((id, entry) -> visitor.material(id, entry.variants.get(0).copy(),
                Math.toIntExact(entry.count), Collections.unmodifiableSet(entry.positions)));
    }

    private static Map<String, Entry> calculate(Visitor visitor) {
        Map<String, StfrManualRecipes.ManualRecipe> conversions = new HashMap<>();
        for (StfrManualRecipes.ManualRecipe recipe : StfrManualRecipes.INSTANCE.recipeOrderedList)
            conversions.put(key(recipe.outputItem[0].getSingle()), recipe);

        Map<String, Entry> totals = new LinkedHashMap<>();
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            Block block = cell.expected.getBlock();
            // HBM's BlockMeta drops its state meta via getDrops(), but leaves
            // damageDropped() at Block's default (zero). Preserve the item variant.
            int itemMeta = block instanceof BlockMeta
                    ? block.getMetaFromState(cell.expected)
                    : block.damageDropped(cell.expected);
            ItemStack stack = new ItemStack(block, 1, itemMeta);
            if (stack.isEmpty())
                throw new IllegalStateException("No construction item for " + block.getRegistryName());
            add(stack, 1, conversions, totals, new HashSet<>(), cell.localPos);
            if (visitor != null) {
                List<StfrManualRecipes.ManualRecipe> steps = new ArrayList<>();
                StfrManualRecipes.ManualRecipe operation = conversions.get(key(stack));
                while (operation != null) {
                    steps.add(0, operation);
                    operation = conversions.get(key(operation.inputItem[0].getStack()));
                }
                visitor.part(cell, stack, steps);
            }
        }

        return totals;
    }

    private static void add(ItemStack stack, long count, Map<String, StfrManualRecipes.ManualRecipe> conversions,
            Map<String, Entry> totals, Set<String> visiting, BlockPos pos) {
        String itemKey = key(stack);
        StfrManualRecipes.ManualRecipe recipe = conversions.get(itemKey);
        if (recipe == null) {
            accumulate(itemKey, Collections.singletonList(stack), count, totals, pos);
            return;
        }
        if (!visiting.add(itemKey))
            throw new IllegalStateException("Circular STFR manual recipe for " + itemKey);
        for (AStack ingredient : recipe.inputItem) {
            if (ingredient == null)
                continue;
            if (ingredient instanceof OreDictStack) {
                OreDictStack ore = (OreDictStack) ingredient;
                accumulate("ore:" + ore.name, ore.extractForJEI(), count * ore.count(), totals, pos);
            } else {
                ItemStack input = ingredient.getStack();
                if (input == null || input.isEmpty())
                    throw new IllegalStateException("Empty ingredient in " + recipe.getInternalName());
                add(input, count * ingredient.count(), conversions, totals, visiting, pos);
            }
        }
        visiting.remove(itemKey);
    }

    private static void accumulate(String key, List<ItemStack> variants, long count, Map<String, Entry> totals,
            BlockPos pos) {
        if (variants.isEmpty())
            throw new IllegalStateException("No items for STFR material " + key);
        Entry entry = totals.get(key);
        if (entry == null)
            totals.put(key, new Entry(variants, count));
        else
            entry.count += count;
        totals.get(key).positions.add(pos);
    }

    private static String key(ItemStack stack) {
        return stack.getItem().getRegistryName() + ":" + stack.getMetadata() + ":"
                + (stack.hasTagCompound() ? stack.getTagCompound() : "");
    }

    private static final class Entry {

        final Set<BlockPos> positions = new HashSet<>();
        final List<ItemStack> variants;
        long count;

        Entry(List<ItemStack> variants, long count) {
            this.variants = variants;
            this.count = count;
        }
    }
}
