package net.fodoth.skina.goldenparadigm.compat.jei.structure;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.client.projector.GPProjectorCopy;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

/**
 * JEI 的多方块结构页。
 *
 * <p>整页自绘：场景、候选栏、材料表、等级滑条与重置按钮都由 {@link GPStructureJeiWidgets}
 * 处理，输入由页级 {@code IJeiGuiEventListener} 分发。几何与 EMI 结构页相同。</p>
 */
public final class GPStructureJeiCategory implements IRecipeCategory<GPStructureJeiRecipe> {

    public static final RecipeType<GPStructureJeiRecipe> TYPE =
            type("structure");
    public static final RecipeType<GPStructureJeiRecipe> ADVANCED_TYPE =
            type("structure_advanced");
    public static final RecipeType<GPStructureJeiRecipe> VACUUM_TYPE =
            type("structure_vacuum");
    public static final RecipeType<GPStructureJeiRecipe> SHELL_FACTORY_TYPE =
            type("structure_shell_factory");
    public static final RecipeType<GPStructureJeiRecipe> PORT_ASSEMBLY_TYPE =
            type("structure_port_assembly");
    public static final RecipeType<GPStructureJeiRecipe> COAL_GENERATOR_TYPE =
            type("structure_coal_generator");

    public static RecipeType<GPStructureJeiRecipe> type(String path) {
        return RecipeType.create(GoldenParadigm.MODID, path,
                GPStructureJeiRecipe.class);
    }

    private final RecipeType<GPStructureJeiRecipe> type;
    private final IDrawable icon;
    private final String titleKey;

    public GPStructureJeiCategory(IGuiHelper helper) {
        this(helper, TYPE, new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure");
    }

    public GPStructureJeiCategory(IGuiHelper helper, RecipeType<GPStructureJeiRecipe> type,
                                  ItemStack icon, String titleKey) {
        this.type = type;
        this.icon = helper.createDrawableItemStack(icon);
        this.titleKey = titleKey;
    }

    @Override
    public @NotNull RecipeType<GPStructureJeiRecipe> getRecipeType() {
        return this.type;
    }

    @Override
    public @NotNull Component getTitle() {
        return Component.translatable(this.titleKey);
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public int getWidth() {
        return GPStructureJeiRecipe.WIDTH;
    }

    @Override
    public int getHeight() {
        return GPStructureJeiRecipe.HEIGHT;
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder,
                          GPStructureJeiRecipe recipe,
                          @NotNull IFocusGroup focuses) {
        // 结构页没有可搜索的原料；登记一张隐藏的纸作为产物，让这一页在配方列表里有个“结果”。
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(DataComponents.CUSTOM_NAME, recipe.title());
        builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(paper);
    }

    @Override
    public void createRecipeExtras(@NotNull IRecipeExtrasBuilder builder,
                                   GPStructureJeiRecipe recipe,
                                   @NotNull IFocusGroup focuses) {
        recipe.openPage();

        var scene = new GPStructureJeiWidgets.Scene(recipe);
        var candidates = new GPStructureJeiWidgets.Candidates(recipe);
        var materials = new GPStructureJeiWidgets.Materials(recipe);
        var copy = new GPStructureJeiWidgets.SmallButton(
                GPStructureJeiRecipe.COPY_X, GPStructureJeiRecipe.COPY_Y, "C",
                "gui.goldenparadigm.structure.copy_to_projector",
                () -> GPProjectorCopy.copyToHeld(recipe.structureId(), recipe.tier(),
                        recipe.titleKey(), recipe.currentEdits()));
        var reset = new GPStructureJeiWidgets.SmallButton(
                GPStructureJeiRecipe.RESET_X, GPStructureJeiRecipe.RESET_Y, "R",
                "gui.goldenparadigm.structure.reset", recipe::resetEdits);
        var layerSlider = new GPStructureJeiWidgets.Slider(recipe, true);
        var tierSlider = recipe.tierCount() > 1
                ? new GPStructureJeiWidgets.Slider(recipe, false) : null;

        builder.addWidget(scene);
        builder.addWidget(candidates);
        builder.addWidget(materials);
        builder.addWidget(layerSlider);
        if (tierSlider != null) {
            builder.addWidget(tierSlider);
        }
        builder.addWidget(copy);
        builder.addWidget(reset);
        builder.addGuiEventListener(
                new GPStructureJeiWidgets.Input(scene, candidates, materials,
                        layerSlider, tierSlider, copy, reset));
    }

    @Override
    public @NotNull ResourceLocation getRegistryName(GPStructureJeiRecipe recipe) {
        return recipe.id();
    }
}
