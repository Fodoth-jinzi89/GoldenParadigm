package net.fodoth.skina.goldenparadigm.client.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactionRecipes;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolerMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolingRecipes;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;

/**
 * 把反应釜系列机器的配方页注册到 JEI。
 *
 * <p>装了 EMI 就整体停用：EMI 侧已经有原生页面，TMRV 还会把 JEI 分类再转一份，
 * 两边都开会让每条配方出现两页。</p>
 *
 * <p>配方类型必须延迟到注册回调里再取。JEI 插件在模组构造阶段就被实例化，
 * 那时 {@code DeferredHolder} 尚未绑定，静态字段里调用 {@code get()} 会抛
 * “Trying to access unbound value”。</p>
 */
@JeiPlugin
public final class GPJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID + "_jei", "chemical_reaction");

    @SuppressWarnings("unchecked")
    private static RecipeType<RecipeHolder<GPChemicalReactionRecipe>> type(
            net.minecraft.world.item.crafting.RecipeType<?> vanilla) {
        return (RecipeType<RecipeHolder<GPChemicalReactionRecipe>>) (RecipeType<?>)
                RecipeType.createFromVanilla(vanilla);
    }

    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return UID;
    }

    private static boolean shouldLoad() {
        return !hasEmi();
    }

    /** 直接问类是否在 classpath 上，任何 shim 都藏不住。 */
    private static boolean hasEmi() {
        try {
            Class.forName("dev.emi.emi.api.EmiPlugin", false,
                    GPJeiPlugin.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    @Override
    public void registerCategories(@NotNull IRecipeCategoryRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        var helper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new GPJeiCategory(helper, GPChemicalReactionRecipes.TYPE.get(),
                        GPReactorMultiblock.MACHINE_ITEM.get(),
                        "jei.goldenparadigm.chemical_reaction"),
                new GPJeiCategory(helper, GPAdvancedReactionRecipes.TYPE.get(),
                        GPAdvancedReactorMultiblock.MACHINE_ITEM.get(),
                        "jei.goldenparadigm.advanced_chemical_reaction"),
                new GPJeiCategory(helper, GPVacuumCoolingRecipes.TYPE.get(),
                        GPVacuumCoolerMultiblock.MACHINE_ITEM.get(),
                        "jei.goldenparadigm.vacuum_cooling"));
    }

    @Override
    public void registerRecipes(@NotNull IRecipeRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        registration.addRecipes(type(GPChemicalReactionRecipes.TYPE.get()),
                level.getRecipeManager().getAllRecipesFor(GPChemicalReactionRecipes.TYPE.get()));
        registration.addRecipes(type(GPAdvancedReactionRecipes.TYPE.get()),
                level.getRecipeManager().getAllRecipesFor(GPAdvancedReactionRecipes.TYPE.get()));
        registration.addRecipes(type(GPVacuumCoolingRecipes.TYPE.get()),
                level.getRecipeManager().getAllRecipesFor(GPVacuumCoolingRecipes.TYPE.get()));
    }

    @Override
    public void registerRecipeCatalysts(@NotNull IRecipeCatalystRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        // 进阶釜也跑基础配方集，所以它同样是基础页的催化剂。
        registration.addRecipeCatalyst(new ItemStack(GPReactorMultiblock.MACHINE_ITEM.get()),
                type(GPChemicalReactionRecipes.TYPE.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPAdvancedReactorMultiblock.MACHINE_ITEM.get()),
                type(GPChemicalReactionRecipes.TYPE.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPAdvancedReactorMultiblock.MACHINE_ITEM.get()),
                type(GPAdvancedReactionRecipes.TYPE.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPVacuumCoolerMultiblock.MACHINE_ITEM.get()),
                type(GPVacuumCoolingRecipes.TYPE.get()));
    }
}
