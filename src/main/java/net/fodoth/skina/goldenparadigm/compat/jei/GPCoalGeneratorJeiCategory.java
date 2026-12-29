package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.compat.emi.GPCoalGeneratorLayout;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 燃煤发电机在 JEI 里的一页，布局与 EMI 页一致。
 */
public final class GPCoalGeneratorJeiCategory implements IRecipeCategory<RecipeHolder<GPRecipe>> {

    private static final ResourceLocation FLAME =
            ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");

    private final RecipeType<RecipeHolder<GPRecipe>> recipeType;
    private final IDrawable icon;
    private final Component title;

    public GPCoalGeneratorJeiCategory(IGuiHelper helper,
                                      Item icon, String titleKey,
                                      RecipeType<RecipeHolder<GPRecipe>> recipeType) {
        this.recipeType = recipeType;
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
        return GPCoalGeneratorLayout.WIDTH;
    }

    @Override
    public int getHeight() {
        return GPCoalGeneratorLayout.HEIGHT;
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder,
                          RecipeHolder<GPRecipe> holder,
                          @NotNull IFocusGroup focuses) {
        GPCoalGeneratorRecipe recipe = (GPCoalGeneratorRecipe) holder.value();
        IRecipeSlotBuilder inputSlot =
                builder.addInputSlot(GPCoalGeneratorLayout.INPUT_X, GPCoalGeneratorLayout.INPUT_Y);
        if (!recipe.inputs().isEmpty()) {
            addStack(inputSlot, recipe.inputs().getFirst());
        }
        IRecipeSlotBuilder outputSlot =
                builder.addOutputSlot(GPCoalGeneratorLayout.OUTPUT_X, GPCoalGeneratorLayout.OUTPUT_Y);
        if (!recipe.outputs().isEmpty()) {
            addStack(outputSlot, recipe.outputs().getFirst());
        }
    }

    private static void addStack(IRecipeSlotBuilder slot, GPRecipeStack stack) {
        switch (stack.kind()) {
            case ITEM -> {
                ItemStack item = stack.toItemStack();
                if (!item.isEmpty()) {
                    slot.addItemStack(item);
                }
            }
            case FLUID -> {
                FluidStack fluid = stack.toFluidStack();
                if (!fluid.isEmpty()) {
                    slot.addFluidStack(fluid.getFluid(), fluid.getAmount());
                    slot.setFluidRenderer(Math.max(1L, fluid.getAmount()), false, 16, 16);
                }
            }
            default -> {
            }
        }
    }

    @Override
    public void createRecipeExtras(@NotNull IRecipeExtrasBuilder builder,
                                   RecipeHolder<GPRecipe> holder,
                                   @NotNull IFocusGroup focuses) {
        GPCoalGeneratorRecipe recipe = (GPCoalGeneratorRecipe) holder.value();
        builder.addWidget(new FlameWidget(GPCoalGeneratorLayout.flameMillis(recipe.fuelValue())));
        builder.addAnimatedRecipeArrowWidget(GPCoalGeneratorLayout.arrowTicks(recipe.fuelValue()))
                .setPosition(GPCoalGeneratorLayout.ARROW_X, GPCoalGeneratorLayout.ARROW_Y);
        String fuelTextKey = GPCoalGeneratorFuel.isFluidFuel(recipe)
                ? "goldenparadigm.coal_generator.fluid_fuel_value"
                : "goldenparadigm.coal_generator.fuel_value";
        builder.addText(List.of(Component.translatable(
                        fuelTextKey,
                        GPEnergyFormat.formatExpandedWithUnit(recipe.fuelValue(), "FE"))),
                        GPCoalGeneratorLayout.WIDTH - GPCoalGeneratorLayout.TEXT_X,
                        GPCoalGeneratorLayout.TEXT_HEIGHT)
                .setPosition(GPCoalGeneratorLayout.TEXT_X, GPCoalGeneratorLayout.TEXT_Y)
                .setColor(GPCoalGeneratorLayout.TEXT_COLOUR)
                .setShadow(false);
    }

    /** 动态熔炉火焰：随燃料燃烧周期从满焰逐帧收缩。 */
    private record FlameWidget(int cycleMillis) implements IRecipeWidget {

        @Override
        public ScreenPosition getPosition() {
            return new ScreenPosition(GPCoalGeneratorLayout.FLAME_X,
                    GPCoalGeneratorLayout.FLAME_Y);
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            long phase = System.currentTimeMillis() % this.cycleMillis;
            int lit = Math.max(1, GPCoalGeneratorLayout.FLAME_SIZE
                    - (int) (phase * GPCoalGeneratorLayout.FLAME_SIZE / this.cycleMillis));
            graphics.blitSprite(FLAME,
                    GPCoalGeneratorLayout.FLAME_SIZE, GPCoalGeneratorLayout.FLAME_SIZE,
                    0, GPCoalGeneratorLayout.FLAME_SIZE - lit,
                    0, GPCoalGeneratorLayout.FLAME_SIZE - lit,
                    GPCoalGeneratorLayout.FLAME_SIZE, lit);
        }
    }
}
