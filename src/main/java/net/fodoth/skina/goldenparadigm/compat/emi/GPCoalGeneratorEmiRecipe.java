package net.fodoth.skina.goldenparadigm.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 燃煤发电机在 EMI 里的一页：动态火焰、燃料格、动态箭头、余料格与一行燃料热值。
 */
public class GPCoalGeneratorEmiRecipe implements EmiRecipe {

    private final ResourceLocation id;
    private final GPCoalGeneratorRecipe recipe;
    private final EmiRecipeCategory category;
    private final EmiIngredient input;
    private final EmiIngredient output;

    public GPCoalGeneratorEmiRecipe(RecipeHolder<GPRecipe> holder,
                                    EmiRecipeCategory category,
                                    @Nullable HolderLookup.Provider registries) {
        this.id = holder.id();
        this.recipe = (GPCoalGeneratorRecipe) holder.value();
        this.category = category;
        this.input = firstIngredient(this.recipe.inputs(), registries);
        this.output = firstIngredient(this.recipe.outputs(), registries);
    }

    private static EmiIngredient firstIngredient(List<GPRecipeStack> stacks,
                                                 @Nullable HolderLookup.Provider registries) {
        for (GPRecipeStack stack : stacks) {
            EmiIngredient ingredient = GPEmiStacks.toEmiIngredient(stack, registries);
            if (ingredient != null && ingredient != EmiStack.EMPTY) {
                return ingredient;
            }
        }
        return EmiStack.EMPTY;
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
        return this.input == EmiStack.EMPTY ? List.of() : List.of(this.input);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return this.output.getEmiStacks();
    }

    @Override
    public int getDisplayWidth() {
        return GPCoalGeneratorLayout.WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return GPCoalGeneratorLayout.HEIGHT;
    }

    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        int flameMillis = GPCoalGeneratorLayout.flameMillis(this.recipe.fuelValue());
        widgets.addTexture(EmiTexture.EMPTY_FLAME,
                GPCoalGeneratorLayout.FLAME_X, GPCoalGeneratorLayout.FLAME_Y);
        widgets.addAnimatedTexture(EmiTexture.FULL_FLAME,
                GPCoalGeneratorLayout.FLAME_X, GPCoalGeneratorLayout.FLAME_Y,
                flameMillis, false, true, true);
        widgets.addSlot(this.input,
                GPCoalGeneratorLayout.INPUT_X, GPCoalGeneratorLayout.INPUT_Y)
                .recipeContext(this);
        widgets.addFillingArrow(GPCoalGeneratorLayout.ARROW_X,
                GPCoalGeneratorLayout.ARROW_Y, flameMillis);
        widgets.addSlot(this.output,
                GPCoalGeneratorLayout.OUTPUT_X, GPCoalGeneratorLayout.OUTPUT_Y)
                .recipeContext(this);
        String fuelTextKey = GPCoalGeneratorFuel.isFluidFuel(this.recipe)
                ? "goldenparadigm.coal_generator.fluid_fuel_value"
                : "goldenparadigm.coal_generator.fuel_value";
        widgets.addText(Component.translatable(fuelTextKey,
                        GPEnergyFormat.formatExpandedWithUnit(this.recipe.fuelValue(), "FE")),
                GPCoalGeneratorLayout.TEXT_X, GPCoalGeneratorLayout.TEXT_Y,
                GPCoalGeneratorLayout.TEXT_COLOUR, false);
    }
}
