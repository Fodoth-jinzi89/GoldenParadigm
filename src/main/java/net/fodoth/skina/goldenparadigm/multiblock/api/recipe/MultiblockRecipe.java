package net.fodoth.skina.goldenparadigm.multiblock.api.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 多方块机器使用的配方接口。
 *
 * <p>它只描述机器需要的两件事：物品/流体视图，以及一次运行的时间与能耗。自定义 kind
 * （要素、化学品）通过配方自己的 {@code inputs()/outputs()} 暴露，机器直接读取，不塞进这个接口。</p>
 */
@SuppressWarnings("NullableProblems")
public interface MultiblockRecipe extends Recipe<MultiblockRecipeInput> {

    List<ItemStack> getItemInputs();

    List<FluidStack> getFluidInputs();

    List<ItemStack> getItemOutputs();

    List<FluidStack> getFluidOutputs();

    int getProcessingTime();

    int getEnergyPerTick();

    @Override
    @NotNull NonNullList<Ingredient> getIngredients();

    @Override
    boolean matches(MultiblockRecipeInput input, @Nullable Level level);

    @Override
    @NotNull ItemStack assemble(MultiblockRecipeInput input, HolderLookup.Provider registries);

    @Override
    @NotNull ItemStack getResultItem(HolderLookup.Provider registries);

    @Override
    default boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    @NotNull RecipeSerializer<?> getSerializer();

    @Override
    @NotNull RecipeType<?> getType();
}
