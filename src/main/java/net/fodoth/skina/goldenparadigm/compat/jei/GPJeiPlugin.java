package net.fodoth.skina.goldenparadigm.compat.jei;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IModIngredientRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiCategory;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiLookup;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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

    @Nullable
    private GPStructureJeiRecipe structureRecipe;

    /**
     * 结构页只有一个实例：页内的等级、换块记录与视角都挂在它上面。
     *
     * <p>创建放在注册回调里而不是字段初始化：等级数要读结构文件，构造得太早会只看到空表。</p>
     */
    private GPStructureJeiRecipe structureRecipe() {
        if (this.structureRecipe == null) {
            this.structureRecipe = new GPStructureJeiRecipe(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                            "structure/chemical_reactor"));
        }
        return this.structureRecipe;
    }

    @SuppressWarnings("unchecked")
    private static RecipeType<RecipeHolder<GPRecipe>> type(
            net.minecraft.world.item.crafting.RecipeType<?> vanilla) {
        return (RecipeType<RecipeHolder<GPRecipe>>) (RecipeType<?>)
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

    /** 要素与 AE key 没有现成的 JEI 类型，由这里补上；EMI 在场时不注册。 */
    @Override
    public void registerIngredients(@NotNull IModIngredientRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        GPJeiStacks.register(registration);
    }

    @Override
    public void registerCategories(@NotNull IRecipeCategoryRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        var helper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new GPJeiCategory(helper, GPRecipeTypes.CHEMICAL_REACTION.get(),
                        GPItems.BASIC_REACTOR_ITEM.get(),
                        "jei.goldenparadigm.chemical_reaction"),
                new GPJeiCategory(helper, GPRecipeTypes.ADVANCED_REACTION.get(),
                        GPItems.ADVANCED_REACTOR_ITEM.get(),
                        "jei.goldenparadigm.advanced_chemical_reaction"),
                new GPJeiCategory(helper, GPRecipeTypes.VACUUM_COOLING.get(),
                        GPItems.VACUUM_COOLER_ITEM.get(),
                        "jei.goldenparadigm.vacuum_cooling"));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper));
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
        registration.addRecipes(type(GPRecipeTypes.CHEMICAL_REACTION.get()),
                level.getRecipeManager().getAllRecipesFor(GPRecipeTypes.CHEMICAL_REACTION.get()));
        registration.addRecipes(type(GPRecipeTypes.ADVANCED_REACTION.get()),
                level.getRecipeManager().getAllRecipesFor(GPRecipeTypes.ADVANCED_REACTION.get()));
        registration.addRecipes(type(GPRecipeTypes.VACUUM_COOLING.get()),
                level.getRecipeManager().getAllRecipesFor(GPRecipeTypes.VACUUM_COOLING.get()));
        registration.addRecipes(GPStructureJeiCategory.TYPE,
                java.util.List.of(structureRecipe()));
    }

    /** 结构页的自绘物品要靠公开的 runtime 入口做 R/U 跳转。 */
    @Override
    public void onRuntimeAvailable(@NotNull mezz.jei.api.runtime.IJeiRuntime runtime) {
        if (!shouldLoad()) {
            return;
        }
        GPStructureJeiLookup.install(runtime);
    }

    @Override
    public void onRuntimeUnavailable() {
        GPStructureJeiLookup.install(null);
    }

    @Override
    public void registerRecipeCatalysts(@NotNull IRecipeCatalystRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        // 进阶釜也跑基础配方集，所以它同样是基础页的催化剂。
        registration.addRecipeCatalyst(new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()),
                type(GPRecipeTypes.CHEMICAL_REACTION.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.ADVANCED_REACTOR_ITEM.get()),
                type(GPRecipeTypes.CHEMICAL_REACTION.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.ADVANCED_REACTOR_ITEM.get()),
                type(GPRecipeTypes.ADVANCED_REACTION.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.VACUUM_COOLER_ITEM.get()),
                type(GPRecipeTypes.VACUUM_COOLING.get()));
        // 对着主机按 U 打开结构页。
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()),
                GPStructureJeiCategory.TYPE);
    }
}
