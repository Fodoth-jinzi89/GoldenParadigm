package net.fodoth.skina.goldenparadigm.multiblock.api.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 配方及其本次运行的扁平视图。
 *
 * <p>与 原实现的实现不同：{@link #matches} 直接委托给配方本身，不再冻结一份 {@code ItemStack}
 * 快照。于是“按 id 匹配、忽略组件”这类规则在搜索、锁定与开工三个节点上天然一致，
 * 也不需要 mixin 去改写基类的匹配调用。</p>
 */
public record MatchedMultiblockRecipe(MultiblockRecipe recipe, List<ItemStack> itemInputs, List<FluidStack> fluidInputs,
                                      List<ItemStack> itemOutputs, List<FluidStack> fluidOutputs, int processingTime,
                                      int energyPerTick) {

    public MatchedMultiblockRecipe(MultiblockRecipe recipe,
                                   List<ItemStack> itemInputs,
                                   List<FluidStack> fluidInputs,
                                   List<ItemStack> itemOutputs,
                                   List<FluidStack> fluidOutputs,
                                   int processingTime,
                                   int energyPerTick) {
        this.recipe = recipe;
        this.itemInputs = List.copyOf(itemInputs);
        this.fluidInputs = List.copyOf(fluidInputs);
        this.itemOutputs = List.copyOf(itemOutputs);
        this.fluidOutputs = List.copyOf(fluidOutputs);
        this.processingTime = processingTime;
        this.energyPerTick = energyPerTick;
    }

    public static MatchedMultiblockRecipe of(MultiblockRecipe recipe) {
        return new MatchedMultiblockRecipe(recipe,
                new ArrayList<>(recipe.getItemInputs()),
                new ArrayList<>(recipe.getFluidInputs()),
                new ArrayList<>(recipe.getItemOutputs()),
                new ArrayList<>(recipe.getFluidOutputs()),
                recipe.getProcessingTime(),
                recipe.getEnergyPerTick());
    }

    public boolean matches(MultiblockRecipeInput input, @Nullable Level level) {
        return this.recipe.matches(input, level);
    }

    public boolean matches(MultiblockRecipeInput input) {
        return this.matches(input, null);
    }
}
