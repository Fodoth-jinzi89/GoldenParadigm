package net.fodoth.skina.goldenparadigm.multiblock.api.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/** 一次配方匹配看到的端口快照：只含物品与流体，其余 kind 由机器自己查。 */
@SuppressWarnings("NullableProblems")
public record MultiblockRecipeInput(List<ItemStack> items, List<FluidStack> fluids)
        implements RecipeInput {

    public static final MultiblockRecipeInput EMPTY = new MultiblockRecipeInput(List.of(), List.of());

    public List<ItemStack> getItems() {
        return this.items;
    }

    public List<FluidStack> getFluids() {
        return this.fluids;
    }

    public boolean isEmpty() {
        return this.items.isEmpty() && this.fluids.isEmpty();
    }

    @Override
    public int size() {
        return this.items.size();
    }

    @Override
    public ItemStack getItem(int index) {
        return this.items.get(index);
    }
}
