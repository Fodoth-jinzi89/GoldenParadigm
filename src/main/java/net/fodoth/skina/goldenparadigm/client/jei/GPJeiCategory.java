package net.fodoth.skina.goldenparadigm.client.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack;
import net.fodoth.skina.goldenparadigm.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.util.GPEnergyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** 化学反应系列机器在 JEI 里的一页；三台机器共用同一套布局。 */
public final class GPJeiCategory implements IRecipeCategory<RecipeHolder<GPChemicalReactionRecipe>> {

    private static final int WIDTH = 168;
    private static final int HEIGHT = 92;
    private static final int CELL = 18;
    private static final int COLUMNS = 3;
    private static final int ROWS = 3;
    private static final int IN_X = 4;
    private static final int OUT_X = 104;
    private static final int GRID_Y = 8;

    private final RecipeType<RecipeHolder<GPChemicalReactionRecipe>> recipeType;
    private final IDrawable icon;
    private final Component title;

    public GPJeiCategory(IGuiHelper helper,
                         net.minecraft.world.item.crafting.RecipeType<?> type,
                         Item icon, String titleKey) {
        // getRecipeType 的泛型只要求是 JEI 的配方类型；这里的持有者恒为化学反应配方。
        @SuppressWarnings("unchecked")
        RecipeType<RecipeHolder<GPChemicalReactionRecipe>> cast =
                (RecipeType<RecipeHolder<GPChemicalReactionRecipe>>) (RecipeType<?>) RecipeType
                        .createFromVanilla(type);
        this.recipeType = cast;
        this.icon = helper.createDrawableItemStack(new ItemStack(icon));
        this.title = Component.translatable(titleKey);
    }

    @Override
    public @NotNull RecipeType<RecipeHolder<GPChemicalReactionRecipe>> getRecipeType() {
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
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder, RecipeHolder<GPChemicalReactionRecipe> holder,
                          @NotNull IFocusGroup focuses) {
        GPChemicalReactionRecipe recipe = holder.value();
        addItems(builder, recipe.inputs(), true);
        addItems(builder, recipe.outputs(), false);
    }

    /** JEI 的分类只摆物品；流体/化学品/要素在 EMI 页里有，这里不重复。 */
    private static void addItems(IRecipeLayoutBuilder builder, List<GPReactionStack> stacks,
                                 boolean input) {
        int index = 0;
        for (GPReactionStack stack : stacks) {
            if (stack.kind() != GPReactionStack.Kind.ITEM || index >= COLUMNS * ROWS) {
                continue;
            }
            ItemStack item = stack.toItemStack();
            if (item.isEmpty()) {
                continue;
            }
            int column = index % COLUMNS;
            int row = index / COLUMNS;
            int x = (input ? IN_X : OUT_X) + column * CELL;
            int y = GRID_Y + row * CELL;
            if (input) {
                builder.addInputSlot(x, y).addItemStack(item);
            } else {
                builder.addOutputSlot(x, y).addItemStack(item);
            }
            index++;
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip,
                           RecipeHolder<GPChemicalReactionRecipe> holder,
                           @NotNull IRecipeSlotsView slotsView,
                           double mouseX, double mouseY) {
        GPChemicalReactionRecipe recipe = holder.value();
        if (mouseY < 66 || mouseY > 66 + 40) {
            return;
        }
        tooltip.add(
                Component.translatable("goldenparadigm.chemical_reaction.total_energy",
                        GPEnergyFormat.formatExpandedWithUnit(recipe.totalEnergy(), "FE"))
                        .withStyle(ChatFormatting.GRAY));
        tooltip.add(
                Component.translatable("goldenparadigm.chemical_reaction.energy_per_tick",
                        GPEnergyFormat.formatExpandedWithUnit(recipe.getEnergyPerTick(), "FE/t"))
                        .withStyle(ChatFormatting.GRAY));
        tooltip.add(
                Component.translatable("goldenparadigm.chemical_reaction.duration",
                        GPDurationFormat.format(recipe.getProcessingTime()))
                        .withStyle(ChatFormatting.GRAY));
        tooltip.add(
                Component.translatable("goldenparadigm.chemical_reaction.mode",
                        String.valueOf(recipe.mode())).withStyle(ChatFormatting.GRAY));
    }
}
