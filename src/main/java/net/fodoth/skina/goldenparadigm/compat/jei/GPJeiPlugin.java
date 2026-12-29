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
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.compat.jei.info.GPMultiblockInfoJeiCategory;
import net.fodoth.skina.goldenparadigm.compat.jei.info.GPMultiblockInfoJeiRecipe;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiCategory;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiLookup;
import net.fodoth.skina.goldenparadigm.compat.jei.structure.GPStructureJeiRecipe;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.mioicif.GPMioIcifBridge;
import net.fodoth.skina.goldenparadigm.compat.valkyrie.GPValkyrieBridge;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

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
    private List<GPStructureJeiRecipe> structureRecipes;

    /**
     * 三台机器各一页结构预览；页内的等级、换块记录与视角都挂在各自实例上。
     *
     * <p>创建放在注册回调里而不是字段初始化：等级数要读结构文件，构造得太早会只看到空表。</p>
     */
    private List<GPStructureJeiRecipe> structureRecipes() {
        if (this.structureRecipes == null) {
            this.structureRecipes = List.of(
                    structureRecipe("chemical_reactor",
                            "gui.goldenparadigm.structure.chemical_reactor"),
                    structureRecipe("advanced_chemical_reactor",
                            "gui.goldenparadigm.structure.advanced_chemical_reactor"),
                    structureRecipe("vacuum_cooler",
                            "gui.goldenparadigm.structure.vacuum_cooler"),
                    structureRecipe("shell_factory",
                            "gui.goldenparadigm.structure.shell_factory"),
                    structureRecipe("port_assembly",
                            "gui.goldenparadigm.structure.port_assembly"),
                    structureRecipe("coal_generator",
                            "gui.goldenparadigm.structure.coal_generator"));
        }
        return this.structureRecipes;
    }

    private static GPStructureJeiRecipe structureRecipe(String structure, String titleKey) {
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, structure);
        ResourceLocation expanded = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, structure + "_t2");
        return new GPStructureJeiRecipe(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                        "structure/" + structure), base, expanded, titleKey);
    }

    private record ExternalStructurePage(RecipeType<GPStructureJeiRecipe> type,
                                         GPStructureJeiRecipe recipe,
                                         GPStructurePageSource source) {
    }

    @Nullable
    private List<ExternalStructurePage> externalPages;

    /** ValkyrieLib 机器的结构页；虚空采矿机与月亮能数组各一页，页内滑条切等级。 */
    private List<ExternalStructurePage> externalPages() {
        if (this.externalPages == null) {
            List<ExternalStructurePage> pages = new ArrayList<>();
            for (GPStructurePageSource source : GPValkyrieBridge.pageSources()) {
                pages.add(new ExternalStructurePage(
                        GPStructureJeiCategory.type(source.id().getPath()),
                        new GPStructureJeiRecipe(source), source));
            }
            for (GPStructurePageSource source : GPMioIcifBridge.pageSources()) {
                pages.add(new ExternalStructurePage(
                        GPStructureJeiCategory.type(source.id().getPath()),
                        new GPStructureJeiRecipe(source), source));
            }
            this.externalPages = List.copyOf(pages);
        }
        return this.externalPages;
    }

    @Nullable
    private List<GPMultiblockInfoJeiRecipe> infoRecipes;

    /** 每台机器一页说明；正文在这里按 EMI 的宽度折行，类别高度取最长的那页。 */
    private List<GPMultiblockInfoJeiRecipe> infoRecipes() {
        if (this.infoRecipes == null) {
            this.infoRecipes = List.of(
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/chemical_reactor"),
                            new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()),
                            "block.goldenparadigm.chemical_plant_controller",
                            "gui.goldenparadigm.multiblock_info.chemical_reactor"),
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/advanced_chemical_reactor"),
                            new ItemStack(GPItems.ADVANCED_REACTOR_ITEM.get()),
                            "block.goldenparadigm.advanced_chemical_plant_controller",
                            "gui.goldenparadigm.multiblock_info.advanced_chemical_reactor"),
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/vacuum_cooler"),
                            new ItemStack(GPItems.VACUUM_COOLER_ITEM.get()),
                            "block.goldenparadigm.vacuum_cooler_controller",
                            "gui.goldenparadigm.multiblock_info.vacuum_cooler"),
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/shell_factory"),
                            new ItemStack(GPItems.SHELL_FACTORY_ITEM.get()),
                            "block.goldenparadigm.shell_factory_controller",
                            "gui.goldenparadigm.multiblock_info.shell_factory"),
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/port_assembly"),
                            new ItemStack(GPItems.PORT_ASSEMBLY_ITEM.get()),
                            "block.goldenparadigm.port_assembly_controller",
                            "gui.goldenparadigm.multiblock_info.port_assembly"),
                    new GPMultiblockInfoJeiRecipe(
                            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                                    "multiblock_info/coal_generator"),
                            new ItemStack(GPItems.COAL_GENERATOR_ITEM.get()),
                            "block.goldenparadigm.coal_generator_controller",
                            "gui.goldenparadigm.multiblock_info.coal_generator"));
        }
        return this.infoRecipes;
    }

    @SuppressWarnings("unchecked")
    static RecipeType<RecipeHolder<GPRecipe>> type(
            net.minecraft.world.item.crafting.RecipeType<?> vanilla) {
        return (RecipeType<RecipeHolder<GPRecipe>>) (RecipeType<?>)
                RecipeType.createFromVanilla(vanilla);
    }

    private static RecipeType<RecipeHolder<GPRecipe>> coalFluidType() {
        return RecipeType.createRecipeHolderType(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                        "coal_generator_fluid"));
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
                        "jei.goldenparadigm.vacuum_cooling"),
                new GPJeiCategory(helper, GPRecipeTypes.SHELL_FACTORY.get(),
                        GPItems.SHELL_FACTORY_ITEM.get(),
                        "jei.goldenparadigm.shell_factory"),
                new GPJeiCategory(helper, GPRecipeTypes.PORT_ASSEMBLY.get(),
                        GPItems.PORT_ASSEMBLY_ITEM.get(),
                        "jei.goldenparadigm.port_assembly"),
                new GPCoalGeneratorJeiCategory(helper,
                        GPItems.COAL_GENERATOR_ITEM.get(),
                        "jei.goldenparadigm.coal_generator",
                        type(GPRecipeTypes.COAL_GENERATOR.get())),
                new GPCoalGeneratorJeiCategory(helper,
                        GPItems.COAL_GENERATOR_ITEM.get(),
                        "jei.goldenparadigm.coal_generator_fluid",
                        coalFluidType()));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper,
                GPStructureJeiCategory.ADVANCED_TYPE,
                new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure.advanced"));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper,
                GPStructureJeiCategory.VACUUM_TYPE,
                new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure.vacuum"));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper,
                GPStructureJeiCategory.SHELL_FACTORY_TYPE,
                new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure.shell_factory"));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper,
                GPStructureJeiCategory.PORT_ASSEMBLY_TYPE,
                new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure.port_assembly"));
        registration.addRecipeCategories(new GPStructureJeiCategory(helper,
                GPStructureJeiCategory.COAL_GENERATOR_TYPE,
                new ItemStack(GPItems.PROJECTOR.get()),
                "jei.goldenparadigm.structure.coal_generator"));
        for (ExternalStructurePage page : externalPages()) {
            registration.addRecipeCategories(new GPStructureJeiCategory(helper, page.type(),
                    new ItemStack(GPItems.PROJECTOR.get()), page.source().titleKey()));
        }

        for (GPMultiblockInfoJeiRecipe info : infoRecipes()) {
            registration.addRecipeCategories(new GPMultiblockInfoJeiCategory(helper, info));
        }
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
        registration.addRecipes(type(GPRecipeTypes.SHELL_FACTORY.get()),
                level.getRecipeManager().getAllRecipesFor(GPRecipeTypes.SHELL_FACTORY.get()));
        registration.addRecipes(type(GPRecipeTypes.PORT_ASSEMBLY.get()),
                level.getRecipeManager().getAllRecipesFor(GPRecipeTypes.PORT_ASSEMBLY.get()));
        registration.addRecipes(type(GPRecipeTypes.COAL_GENERATOR.get()),
                GPCoalGeneratorFuel.fuelRecipes(level.getRecipeManager()));
        registration.addRecipes(coalFluidType(),
                GPCoalGeneratorFuel.fluidFuelRecipes(level.getRecipeManager()));
        List<GPStructureJeiRecipe> structures = structureRecipes();
        registration.addRecipes(GPStructureJeiCategory.TYPE, List.of(structures.get(0)));
        registration.addRecipes(GPStructureJeiCategory.ADVANCED_TYPE, List.of(structures.get(1)));
        registration.addRecipes(GPStructureJeiCategory.VACUUM_TYPE, List.of(structures.get(2)));
        registration.addRecipes(GPStructureJeiCategory.SHELL_FACTORY_TYPE,
                List.of(structures.get(3)));
        registration.addRecipes(GPStructureJeiCategory.PORT_ASSEMBLY_TYPE,
                List.of(structures.get(4)));
        registration.addRecipes(GPStructureJeiCategory.COAL_GENERATOR_TYPE,
                List.of(structures.get(5)));
        for (ExternalStructurePage page : externalPages()) {
            registration.addRecipes(page.type(), List.of(page.recipe()));
        }
        for (GPMultiblockInfoJeiRecipe info : infoRecipes()) {
            registration.addRecipes(info.type(), List.of(info));
        }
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
    public void registerGuiHandlers(@NotNull IGuiHandlerRegistration registration) {
        if (!shouldLoad()) {
            return;
        }
        registration.addGhostIngredientHandler(GPJizhiStaffScreen.class,
                new GPJizhiStaffJeiGhostHandler());
        registration.addGuiScreenHandler(GPJizhiStaffScreen.class,
                new GPJizhiStaffJeiScreenHandler());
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
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.SHELL_FACTORY_ITEM.get()),
                type(GPRecipeTypes.SHELL_FACTORY.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.PORT_ASSEMBLY_ITEM.get()),
                type(GPRecipeTypes.PORT_ASSEMBLY.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.COAL_GENERATOR_ITEM.get()),
                type(GPRecipeTypes.COAL_GENERATOR.get()));
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.COAL_GENERATOR_ITEM.get()),
                coalFluidType());
        // 对着主机按 U 打开对应机器的结构页。
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()),
                GPStructureJeiCategory.TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.ADVANCED_REACTOR_ITEM.get()),
                GPStructureJeiCategory.ADVANCED_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.VACUUM_COOLER_ITEM.get()),
                GPStructureJeiCategory.VACUUM_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.SHELL_FACTORY_ITEM.get()),
                GPStructureJeiCategory.SHELL_FACTORY_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.PORT_ASSEMBLY_ITEM.get()),
                GPStructureJeiCategory.PORT_ASSEMBLY_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(GPItems.COAL_GENERATOR_ITEM.get()),
                GPStructureJeiCategory.COAL_GENERATOR_TYPE);
        for (ExternalStructurePage page : externalPages()) {
            for (ItemStack catalyst : page.source().catalysts()) {
                registration.addRecipeCatalyst(catalyst, page.type());
            }
        }
        // 每台机器一个说明分类，U 因而只翻出自己那一页。
        for (GPMultiblockInfoJeiRecipe info : infoRecipes()) {
            registration.addRecipeCatalyst(info.machine(), info.type());
        }
    }
}
