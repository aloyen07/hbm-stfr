package fun.aloyenz.funbook;

import java.util.*;
import java.util.function.Consumer;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

/** Material and assembly data supplied by a book, with no dependency on a recipe viewer. */
public final class Construction {

    public static Consumer<ItemStack> recipes;
    public final List<Material> materials = new ArrayList<>();
    public final Map<BlockPos, Part> parts = new LinkedHashMap<>();
    public record Material(String id, ItemStack stack, int count, Set<BlockPos> positions) {

    }
    public record Part(ItemStack stack, ItemStack source, String purpose, String orientation, String wand,
            List<Operation> operations, Set<BlockPos> positions) {

    }
    public record Operation(String verb, ItemStack tool, List<ItemStack> costs) {

    }
}
