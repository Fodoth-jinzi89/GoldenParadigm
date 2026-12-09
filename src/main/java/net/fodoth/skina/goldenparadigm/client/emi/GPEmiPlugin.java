package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.client.GPAdvancedReactorScreen;
import net.fodoth.skina.goldenparadigm.client.GPMachineScreen;
import net.fodoth.skina.goldenparadigm.client.GPVacuumCoolerScreen;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureEmiRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactionRecipes;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPAdvancedReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolerMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPVacuumCoolingRecipes;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

/** 把三台机器的配方页注册到 EMI。 */
@EmiEntrypoint
public final class GPEmiPlugin implements EmiPlugin {

    public static final EmiRecipeCategory CATEGORY = category("chemical_reaction",
            GPReactorMultiblock.MACHINE_ITEM.get());
    public static final EmiRecipeCategory ADVANCED_CATEGORY = category("advanced_chemical_reaction",
            GPAdvancedReactorMultiblock.MACHINE_ITEM.get());
    public static final EmiRecipeCategory VACUUM_CATEGORY = category("vacuum_cooling",
            GPVacuumCoolerMultiblock.MACHINE_ITEM.get());

    private static EmiRecipeCategory category(String path, Item icon) {
        return new EmiRecipeCategory(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, path),
                EmiStack.of(new ItemStack(icon)));
    }

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void register(EmiRegistry registry) {
        @Nullable HolderLookup.Provider registries = GPReactionEmiRecipe.registries();

        addPage(registry, CATEGORY, GPChemicalReactionRecipes.TYPE.get(), registries,
                GPReactorMultiblock.MACHINE_ITEM.get(),
                // 进阶釜也跑基础配方集，所以它同样是这一页的工作站。
                GPAdvancedReactorMultiblock.MACHINE_ITEM.get());
        addPage(registry, ADVANCED_CATEGORY, GPAdvancedReactionRecipes.TYPE.get(), registries,
                GPAdvancedReactorMultiblock.MACHINE_ITEM.get());
        addPage(registry, VACUUM_CATEGORY, GPVacuumCoolingRecipes.TYPE.get(), registries,
                GPVacuumCoolerMultiblock.MACHINE_ITEM.get());

        // 结构预览页：侧栏独立分类，催化剂仍是主机本身。
        registry.addCategory(GPStructureEmiRecipe.category());
        registry.addWorkstation(GPStructureEmiRecipe.category(),
                EmiStack.of(GPStructureEmiRecipe.catalyst()));
        registry.addRecipe(new GPStructureEmiRecipe(ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "structure/chemical_reactor")));

        // 每台机器一页说明。催化剂按页登记，所以对某一台主机按 U 只会翻出它自己那一页。
        registry.addCategory(GPMultiblockInfoEmiRecipe.category());
        addInfoPage(registry, "chemical_reactor",
                GPReactorMultiblock.MACHINE_ITEM.get(),
                "block.goldenparadigm.chemical_plant_controller");
        addInfoPage(registry, "advanced_chemical_reactor",
                GPAdvancedReactorMultiblock.MACHINE_ITEM.get(),
                "block.goldenparadigm.advanced_chemical_plant_controller");
        addInfoPage(registry, "vacuum_cooler",
                GPVacuumCoolerMultiblock.MACHINE_ITEM.get(),
                "block.goldenparadigm.vacuum_cooler_controller");

        // EMI 按屏幕类精确匹配 bounds provider，三个窗口各登记一次。
        registry.addScreenBoundsProvider(GPMachineScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPAdvancedReactorScreen.class, GPEmiPlugin::kettleBounds);
        registry.addScreenBoundsProvider(GPVacuumCoolerScreen.class, GPEmiPlugin::kettleBounds);
    }

    private static void addPage(
            EmiRegistry registry, EmiRecipeCategory category,
            RecipeType<GPChemicalReactionRecipe> type,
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

    private static Bounds kettleBounds(GPMachineScreen screen) {
        return new Bounds(screen.panelLeft(), screen.panelTop(),
                screen.sidebarRight() - screen.panelLeft(),
                screen.sidebarBottom() - screen.panelTop());
    }
}
