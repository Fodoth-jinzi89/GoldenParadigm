package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

/**
 * 产能机器的燃料配方：输入一份燃料、产出一份余料，并携带总热值。
 *
 * <p>与耗能配方不同，这里没有“每 tick 能耗”和“加工时长”：热值是一次燃料能发出的总 FE，
 * 实际输出功率由机器上安装的动力仓决定，因此运行多久、每秒产多少都由主机计算。</p>
 */
public class GPCoalGeneratorRecipe extends GPRecipe {

    public static final String ID = "coal_generator";

    private final long fuelValue;

    public GPCoalGeneratorRecipe(List<GPRecipeStack> inputs,
                                 List<GPRecipeStack> outputs,
                                 long fuelValue,
                                 int mode,
                                 RecipeType<?> type,
                                 RecipeSerializer<?> serializer) {
        super(inputs, outputs, 1, 0, mode, type, serializer);
        this.fuelValue = Math.max(0L, fuelValue);
    }

    /** 一份燃料能放出的总能量（FE）。 */
    public long fuelValue() {
        return this.fuelValue;
    }
}
