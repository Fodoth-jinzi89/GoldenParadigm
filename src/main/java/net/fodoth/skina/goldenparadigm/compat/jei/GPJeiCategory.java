package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.ScrollbarVisibility;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.compat.emi.GPReactionLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 化学反应系列机器在 JEI 里的一页。
 *
 * <p>与 EMI 页是同一份布局（{@link GPReactionLayout}）：输入、输出各一块 3×3 的分页网格，
 * 中间箭头按配方时长填充，下方四行能量/时长/模式。网格翻页、滚轮与滚动条交给 JEI 自己的
 * {@code IScrollGridWidget}，因此 R/U、悬停与拖拽的行为和 JEI 其它配方页一致。</p>
 *
 * <p>JEI 没有「概率产物」这个概念，EMI 自己画的概率说明改为槽位 tooltip，文案与格式沿用 EMI。</p>
 */
public final class GPJeiCategory implements IRecipeCategory<RecipeHolder<GPRecipe>> {

    /** 箭头最短可见时长，10 tick 即 500 ms，与 EMI 页一致。 */
    private static final int MIN_ARROW_TICKS = 10;

    private static final int TEXT_HEIGHT = 10;
    private static final int TEXT_COLOUR = 0xFF404040;

    private final RecipeType<RecipeHolder<GPRecipe>> recipeType;
    private final IDrawable icon;
    private final Component title;

    public GPJeiCategory(IGuiHelper helper,
                         net.minecraft.world.item.crafting.RecipeType<?> type,
                         Item icon, String titleKey) {
        // getRecipeType 的泛型只要求是 JEI 的配方类型；这里的持有者恒为化学反应配方。
        @SuppressWarnings("unchecked")
        RecipeType<RecipeHolder<GPRecipe>> cast =
                (RecipeType<RecipeHolder<GPRecipe>>) (RecipeType<?>) RecipeType
                        .createFromVanilla(type);
        this.recipeType = cast;
        this.icon = helper.createDrawableItemStack(new ItemStack(icon));
        this.title = Component.translatable(titleKey);
    }

    @Override
    public @NotNull RecipeType<RecipeHolder<GPRecipe>> getRecipeType() {
        return this.recipeType;
    }

    @Override
    public @NotNull Component getTitle() {
        return this.title;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public int getWidth() {
        return GPReactionLayout.WIDTH;
    }

    @Override
    public int getHeight() {
        return GPReactionLayout.HEIGHT;
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder, RecipeHolder<GPRecipe> holder,
                          @NotNull IFocusGroup focuses) {
        GPRecipe recipe = holder.value();
        @Nullable HolderLookup.Provider registries = registries();
        addSlots(builder, recipe.inputs(), true, registries);
        addSlots(builder, recipe.outputs(), false, registries);
    }

    /**
     * 为每个条目建一格；坐标由分页网格在渲染时设置，这里不预设。
     *
     * <p>条目无法表示时也保留空格，否则后面的条目会向前挤，和数据包顺序对不上。</p>
     */
    private static void addSlots(IRecipeLayoutBuilder builder, List<GPRecipeStack> stacks,
                                 boolean input,
                                 @Nullable HolderLookup.Provider registries) {
        for (GPRecipeStack stack : stacks) {
            IRecipeSlotBuilder slot = input
                    ? builder.addInputSlot()
                    : builder.addOutputSlot();
            GPJeiStacks.addTo(slot, stack, registries);
            GPJeiStacks.addChanceTooltip(slot, stack, input);
        }
    }

    @Override
    public void createRecipeExtras(@NotNull IRecipeExtrasBuilder builder,
                                   RecipeHolder<GPRecipe> holder,
                                   @NotNull IFocusGroup focuses) {
        addGrid(builder, RecipeIngredientRole.INPUT, GPReactionLayout.INPUT_X);
        addGrid(builder, RecipeIngredientRole.OUTPUT, GPReactionLayout.OUTPUT_X);

        GPRecipe recipe = holder.value();
        builder.addAnimatedRecipeArrowWidget(arrowTicks(recipe))
                .setPosition(GPReactionLayout.ARROW_X, GPReactionLayout.ARROW_Y);

        addFigures(builder, recipe);
    }

    private static void addGrid(IRecipeExtrasBuilder builder, RecipeIngredientRole role, int x) {
        List<IRecipeSlotDrawable> slots = builder.getRecipeSlots().getSlots(role);
        builder.addScrollGridWidget(slots, GPReactionLayout.COLUMNS, GPReactionLayout.ROWS)
                .setScrollbarVisibility(ScrollbarVisibility.ENABLED)
                .setPosition(x, GPReactionLayout.GRID_Y);
    }

    /** 一次合成的箭头周期；过短的配方也保留可见的动画。 */
    private static int arrowTicks(GPRecipe recipe) {
        return Math.max(MIN_ARROW_TICKS, recipe.getProcessingTime());
    }

    private static void addFigures(IRecipeExtrasBuilder builder, GPRecipe recipe) {
        int y = GPReactionLayout.TEXT_Y;
        int step = GPReactionLayout.LINE_HEIGHT;

        addText(builder, Component.translatable(
                "goldenparadigm.chemical_reaction.total_energy",
                GPEnergyFormat.formatExpandedWithUnit(recipe.totalEnergy(), "FE")), y);

        addText(builder, Component.translatable(
                "goldenparadigm.chemical_reaction.energy_per_tick",
                GPEnergyFormat.formatExpandedWithUnit(recipe.getEnergyPerTick(), "FE/t")),
                y + step);

        addText(builder, Component.translatable(
                "goldenparadigm.chemical_reaction.duration",
                GPDurationFormat.format(recipe.getProcessingTime())), y + step * 2);

        // 模式按数据包里的整数原样显示，0 也照写：玩家要在端口里输入的就是这个数。
        addText(builder, Component.translatable(
                "goldenparadigm.chemical_reaction.mode",
                String.valueOf(recipe.mode())), y + step * 3);
    }

    private static void addText(IRecipeExtrasBuilder builder, Component text, int y) {
        builder.addText(List.of(text),
                        GPReactionLayout.WIDTH - GPReactionLayout.TEXT_X, TEXT_HEIGHT)
                .setPosition(GPReactionLayout.TEXT_X, y)
                .setColor(TEXT_COLOUR)
                .setShadow(false);
    }

    @Nullable
    private static HolderLookup.Provider registries() {
        var level = Minecraft.getInstance().level;
        return level == null ? null : level.registryAccess();
    }
}
