package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack;
import net.fodoth.skina.goldenparadigm.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.util.GPEnergyFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 化学反应釜在 EMI 里的一页。
 *
 * <p>布局照参考模板：带滚动条的输入网格、动画箭头、带滚动条的输出网格，下面写能量与时长。
 * 两个网格内部翻页，所以超过九条输入的反应也能放进同一块面板。</p>
 */
public class GPReactionEmiRecipe implements EmiRecipe {

    /** 箭头动画：每个配方一个周期，但不短于可读时长。 */
    private static final int MIN_ARROW_MILLIS = 500;
    private static final int TICK_MILLIS = 50;

    private final ResourceLocation id;
    private final GPChemicalReactionRecipe recipe;
    private final EmiRecipeCategory category;
    private final List<EmiIngredient> inputs;
    private final List<EmiIngredient> outputs;
    /** 网格背后的数据包条目，用来补数量徽章。 */
    private final List<GPReactionStack> inputStacks;
    private final List<GPReactionStack> outputStacks;

    public GPReactionEmiRecipe(RecipeHolder<GPChemicalReactionRecipe> holder,
                               EmiRecipeCategory category,
                               @Nullable HolderLookup.Provider registries) {
        this.id = holder.id();
        this.recipe = holder.value();
        this.category = category;
        this.inputStacks = this.recipe.inputs();
        this.outputStacks = this.recipe.outputs();
        this.inputs = convert(this.recipe.inputs(), registries);
        this.outputs = convert(this.recipe.outputs(), registries);
    }

    private static List<EmiIngredient> convert(List<GPReactionStack> stacks,
                                               @Nullable HolderLookup.Provider registries) {
        List<EmiIngredient> converted = new ArrayList<>(stacks.size());
        for (GPReactionStack stack : stacks) {
            EmiIngredient ingredient = GPEmiStacks.toEmiIngredient(stack, registries);
            // 模组缺失时仍占一格，否则格子会静默重排，与数据包对不上。
            if (ingredient == null || ingredient == EmiStack.EMPTY) {
                converted.add(EmiStack.EMPTY);
                continue;
            }
            // EMI 本身懂「概率产物」，会自己画概率并写进 tooltip，这里只把数字交过去。
            converted.add(stack.chance() >= 1.0D
                    ? ingredient
                    : ingredient.setChance((float) stack.chance()));
        }
        return List.copyOf(converted);
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return this.category;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return this.inputs;
    }

    @Override
    public List<EmiStack> getOutputs() {
        List<EmiStack> outputs = new ArrayList<>();
        for (EmiIngredient ingredient : this.outputs) {
            outputs.addAll(ingredient.getEmiStacks());
        }
        return outputs;
    }

    @Override
    public int getDisplayWidth() {
        return GPReactionLayout.WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return GPReactionLayout.HEIGHT;
    }

    /** 关掉：输入是一长串备选时，EMI 会为每次悬停建整棵材料树，不值得。 */
    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        // 每个网格把槽位注册给 holder，悬停 / R / U 因此都由 EMI 处理。
        widgets.add(new GPReactionPagedGrid(
                this.inputs, this.inputStacks,
                GPReactionLayout.INPUT_X, GPReactionLayout.GRID_Y, null, widgets));
        widgets.add(new GPReactionPagedGrid(
                this.outputs, this.outputStacks,
                GPReactionLayout.OUTPUT_X, GPReactionLayout.GRID_Y, this, widgets));

        widgets.addFillingArrow(
                GPReactionLayout.ARROW_X, GPReactionLayout.ARROW_Y, arrowMillis());

        addFigures(widgets);
    }

    /** 一次合成的箭头周期，过短的配方也保留可见的动画。 */
    private int arrowMillis() {
        int perCraft = this.recipe.getProcessingTime() * TICK_MILLIS;
        return Math.max(MIN_ARROW_MILLIS, perCraft);
    }

    private void addFigures(WidgetHolder widgets) {
        int y = GPReactionLayout.TEXT_Y;
        int step = GPReactionLayout.LINE_HEIGHT;

        widgets.addText(Component.translatable("goldenparadigm.chemical_reaction.total_energy",
                        GPEnergyFormat.formatExpandedWithUnit(this.recipe.totalEnergy(), "FE")),
                GPReactionLayout.TEXT_X, y, 0x404040, false);

        widgets.addText(Component.translatable("goldenparadigm.chemical_reaction.energy_per_tick",
                        GPEnergyFormat.formatExpandedWithUnit(this.recipe.getEnergyPerTick(), "FE/t")),
                GPReactionLayout.TEXT_X, y + step, 0x404040, false);

        widgets.addText(Component.translatable("goldenparadigm.chemical_reaction.duration",
                        GPDurationFormat.format(this.recipe.getProcessingTime())),
                GPReactionLayout.TEXT_X, y + step * 2, 0x404040, false);

        // 模式按数据包里的整数原样显示，0 也照写：玩家要在端口里输入的就是这个数。
        widgets.addText(Component.translatable("goldenparadigm.chemical_reaction.mode",
                        String.valueOf(this.recipe.mode())),
                GPReactionLayout.TEXT_X, y + step * 3, 0x404040, false);
    }

    @Nullable
    static HolderLookup.Provider registries() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.registryAccess();
    }
}
