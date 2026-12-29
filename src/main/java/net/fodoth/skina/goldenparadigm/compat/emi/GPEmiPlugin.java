package net.fodoth.skina.goldenparadigm.compat.emi;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPHostScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPAdvancedReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPBasicChemicalReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPCoalGeneratorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPPortAssemblyScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPShellFactoryScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.host.GPVacuumCoolerScreen;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureEmiRecipe;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.mioicif.GPMioIcifBridge;
import net.fodoth.skina.goldenparadigm.compat.valkyrie.GPValkyrieBridge;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPEmiStackBinding;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/** 把三台机器的配方页注册到 EMI。 */
@EmiEntrypoint
public final class GPEmiPlugin implements EmiPlugin {

    public static final EmiRecipeCategory CATEGORY = category("chemical_reaction",
            GPItems.BASIC_REACTOR_ITEM.get());
    public static final EmiRecipeCategory ADVANCED_CATEGORY = category("advanced_chemical_reaction",
            GPItems.ADVANCED_REACTOR_ITEM.get());
    public static final EmiRecipeCategory VACUUM_CATEGORY = category("vacuum_cooling",
            GPItems.VACUUM_COOLER_ITEM.get());
    public static final EmiRecipeCategory SHELL_FACTORY_CATEGORY = category("shell_factory",
            GPItems.SHELL_FACTORY_ITEM.get());
    public static final EmiRecipeCategory PORT_ASSEMBLY_CATEGORY = category("port_assembly",
            GPItems.PORT_ASSEMBLY_ITEM.get());
    public static final EmiRecipeCategory COAL_GENERATOR_CATEGORY = category("coal_generator",
            GPItems.COAL_GENERATOR_ITEM.get());
    public static final EmiRecipeCategory COAL_GENERATOR_FLUID_CATEGORY =
            category("coal_generator_fluid", GPItems.COAL_GENERATOR_ITEM.get());

    private static EmiRecipeCategory category(String path, Item icon) {
        return new EmiRecipeCategory(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, path),
                EmiStack.of(new ItemStack(icon)));
    }

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void register(EmiRegistry registry) {
        // EMI 在场时就把格子绘制钩子接上；配方页可能在玩家打开任何机器窗口之前先渲染。
        GPEmiStackBinding.install();

        @Nullable HolderLookup.Provider registries = GPReactionEmiRecipe.registries();

        addPage(registry, CATEGORY, GPRecipeTypes.CHEMICAL_REACTION.get(), registries,
                GPItems.BASIC_REACTOR_ITEM.get(),
                // 进阶釜也跑基础配方集，所以它同样是这一页的工作站。
                GPItems.ADVANCED_REACTOR_ITEM.get());
        addPage(registry, ADVANCED_CATEGORY, GPRecipeTypes.ADVANCED_REACTION.get(), registries,
                GPItems.ADVANCED_REACTOR_ITEM.get());
        addPage(registry, VACUUM_CATEGORY, GPRecipeTypes.VACUUM_COOLING.get(), registries,
                GPItems.VACUUM_COOLER_ITEM.get());
        addPage(registry, SHELL_FACTORY_CATEGORY, GPRecipeTypes.SHELL_FACTORY.get(), registries,
                GPItems.SHELL_FACTORY_ITEM.get());
        addPage(registry, PORT_ASSEMBLY_CATEGORY, GPRecipeTypes.PORT_ASSEMBLY.get(), registries,
                GPItems.PORT_ASSEMBLY_ITEM.get());
        registry.addCategory(COAL_GENERATOR_CATEGORY);
        registry.addWorkstation(COAL_GENERATOR_CATEGORY,
                EmiStack.of(new ItemStack(GPItems.COAL_GENERATOR_ITEM.get())));
        for (RecipeHolder<GPRecipe> holder : GPCoalGeneratorFuel.fuelRecipes(
                registry.getRecipeManager())) {
            if (holder.value() instanceof GPCoalGeneratorRecipe) {
                registry.addRecipe(new GPCoalGeneratorEmiRecipe(
                        holder, COAL_GENERATOR_CATEGORY, registries));
            }
        }
        registry.addCategory(COAL_GENERATOR_FLUID_CATEGORY);
        registry.addWorkstation(COAL_GENERATOR_FLUID_CATEGORY,
                EmiStack.of(new ItemStack(GPItems.COAL_GENERATOR_ITEM.get())));
        for (RecipeHolder<GPRecipe> holder : GPCoalGeneratorFuel.fluidFuelRecipes(
                registry.getRecipeManager())) {
            if (holder.value() instanceof GPCoalGeneratorRecipe) {
                registry.addRecipe(new GPCoalGeneratorEmiRecipe(
                        holder, COAL_GENERATOR_FLUID_CATEGORY, registries));
            }
        }

        // 结构预览页：侧栏独立分类，催化剂仍是各自主机。
        registry.addDragDropHandler(GPJizhiStaffScreen.class,
                new GPJizhiStaffEmiDragHandler());
        registry.addCategory(GPStructureEmiRecipe.category());
        addStructurePage(registry, "chemical_reactor",
                "gui.goldenparadigm.structure.chemical_reactor",
                GPItems.BASIC_REACTOR_ITEM.get());
        addStructurePage(registry, "advanced_chemical_reactor",
                "gui.goldenparadigm.structure.advanced_chemical_reactor",
                GPItems.ADVANCED_REACTOR_ITEM.get());
        addStructurePage(registry, "vacuum_cooler",
                "gui.goldenparadigm.structure.vacuum_cooler",
                GPItems.VACUUM_COOLER_ITEM.get());
        addStructurePage(registry, "shell_factory",
                "gui.goldenparadigm.structure.shell_factory",
                GPItems.SHELL_FACTORY_ITEM.get());
        addStructurePage(registry, "port_assembly",
                "gui.goldenparadigm.structure.port_assembly",
                GPItems.PORT_ASSEMBLY_ITEM.get());
        addStructurePage(registry, "coal_generator",
                "gui.goldenparadigm.structure.coal_generator",
                GPItems.COAL_GENERATOR_ITEM.get());
        for (GPStructurePageSource source : GPValkyrieBridge.pageSources()) {
            registry.addRecipe(new GPStructureEmiRecipe(source));
        }
        for (GPStructurePageSource source : GPMioIcifBridge.pageSources()) {
            registry.addRecipe(new GPStructureEmiRecipe(source));
        }

        // 每台机器一页说明。催化剂按页登记，所以对某一台主机按 U 只会翻出它自己那一页。
        registry.addCategory(GPMultiblockInfoEmiRecipe.category());
        addInfoPage(registry, "chemical_reactor",
                GPItems.BASIC_REACTOR_ITEM.get(),
                "block.goldenparadigm.chemical_plant_controller");
        addInfoPage(registry, "advanced_chemical_reactor",
                GPItems.ADVANCED_REACTOR_ITEM.get(),
                "block.goldenparadigm.advanced_chemical_plant_controller");
        addInfoPage(registry, "vacuum_cooler",
                GPItems.VACUUM_COOLER_ITEM.get(),
                "block.goldenparadigm.vacuum_cooler_controller");
        addInfoPage(registry, "shell_factory",
                GPItems.SHELL_FACTORY_ITEM.get(),
                "block.goldenparadigm.shell_factory_controller");
        addInfoPage(registry, "port_assembly",
                GPItems.PORT_ASSEMBLY_ITEM.get(),
                "block.goldenparadigm.port_assembly_controller");
        addInfoPage(registry, "coal_generator",
                GPItems.COAL_GENERATOR_ITEM.get(),
                "block.goldenparadigm.coal_generator_controller");

        // EMI 按屏幕类精确匹配 bounds provider，三个窗口各登记一次。
        registry.addScreenBoundsProvider(GPBasicChemicalReactorScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPAdvancedReactorScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPVacuumCoolerScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPShellFactoryScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPPortAssemblyScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPCoalGeneratorScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPJizhiStaffScreen.class, screen -> new Bounds(
                screen.panelLeft(), screen.panelTop(),
                screen.panelWidth(), screen.panelHeight()));
    }

    private static void addStructurePage(EmiRegistry registry, String structure,
                                         String titleKey, Item machine) {
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, structure);
        ResourceLocation expanded = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, structure + "_t2");
        ItemStack icon = new ItemStack(machine);
        registry.addRecipe(new GPStructureEmiRecipe(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                        "structure/" + structure),
                base, expanded, titleKey, icon));
    }

    private static void addPage(
            EmiRegistry registry, EmiRecipeCategory category,
            RecipeType<GPRecipe> type,
            @Nullable HolderLookup.Provider registries, Item... workstations) {
        registry.addCategory(category);
        for (Item workstation : workstations) {
            registry.addWorkstation(category, EmiStack.of(new ItemStack(workstation)));
        }
        registry.getRecipeManager().getAllRecipesFor(type)
                .forEach(holder -> registry.addRecipe(
                        new GPReactionEmiRecipe(holder, category, registries)));
    }

    private static void addInfoPage(EmiRegistry registry, String structure, Item machine,
                                    String nameKey) {
        registry.addRecipe(new GPMultiblockInfoEmiRecipe(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                        "multiblock_info/" + structure),
                new ItemStack(machine), nameKey,
                "gui.goldenparadigm.multiblock_info." + structure));
    }

    private static Bounds kettleBounds(AbstractGPHostScreen screen) {
        return new Bounds(screen.panelLeft(), screen.panelTop(),
                screen.sidebarRight() - screen.panelLeft(),
                screen.sidebarBottom() - screen.panelTop());
    }
}
