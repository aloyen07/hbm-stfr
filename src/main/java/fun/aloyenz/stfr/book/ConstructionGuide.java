package fun.aloyenz.stfr.book;

import java.util.*;

import com.hbm.api.block.IToolable.ToolType;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.items.ModItems;
import fun.aloyenz.funbook.Construction;
import net.minecraft.block.properties.IProperty;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.crafting.StfrConstructionMaterials;
import fun.aloyenz.stfr.crafting.StfrManualRecipes;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

final class ConstructionGuide implements StfrConstructionMaterials.Visitor {

    final Construction guide = new Construction();
    private final Map<String, Set<BlockPos>> groups = new HashMap<>();

    ConstructionGuide() {
        StfrConstructionMaterials.describe(this);
        guide.materials.sort(Comparator.comparingInt(Construction.Material::count).reversed());
    }

    public void material(String id, ItemStack stack, int count, Set<BlockPos> positions) {
        stack.setCount(1);
        guide.materials.add(new Construction.Material(id, stack, count, positions));
    }

    public void part(StfrStructureTemplate.Cell cell, ItemStack stack, List<StfrManualRecipes.ManualRecipe> steps) {
        List<Construction.Operation> operations = new ArrayList<>();
        for (StfrManualRecipes.ManualRecipe recipe : steps) {
            boolean rivet = recipe.tool == ToolType.BOLT;
            List<ItemStack> costs = new ArrayList<>();
            for (AStack input : StfrManualRecipes.materials(recipe)) {
                if (input == null)
                    continue;
                ItemStack cost = input.extractForJEI().get(0).copy();
                cost.setCount(input.count());
                costs.add(cost);
            }
            operations.add(new Construction.Operation(rivet ? "rivet" : "weld",
                    new ItemStack(rivet ? ModItems.boltgun : ModItems.blowtorch), costs));
        }
        String name = cell.expected.getBlock().getRegistryName().getPath();
        Set<BlockPos> group = groups.computeIfAbsent(name + ":" + stack.getMetadata(), k -> new LinkedHashSet<>());
        group.add(cell.localPos);
        List<String> values = new ArrayList<>();
        for (IProperty<?> prop : cell.expected.getPropertyKeys()) {
            if (Arrays.asList("facing", "half", "axis", "open").contains(prop.getName()))
                values.add(cell.expected.getValue(prop).toString().toLowerCase(Locale.ROOT));
        }
        String wand = values.isEmpty()
                ? "fixed"
                : (!StfrConfig.legacyWandFix || cell.miscRole.isRotable() ? "wand" : "manual");
        ItemStack result = stack;
        if (!steps.isEmpty())
            stack = steps.get(0).inputItem[0].getStack().copy();
        stack.setCount(1);
        guide.parts.put(cell.localPos,
                new Construction.Part(result, stack, name, String.join(", ", values), wand, operations, group));
    }
}
