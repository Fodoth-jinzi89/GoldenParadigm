package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeType;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 全部配方类型注册。 */
public final class GPRecipeTypes {

    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, GoldenParadigm.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> CHEMICAL_REACTION =
            TYPES.register(GPRecipe.ID, () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, GPRecipe.ID)));

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> ADVANCED_REACTION =
            TYPES.register("advanced_chemical_reaction", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                            "advanced_chemical_reaction")));

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> VACUUM_COOLING =
            TYPES.register("vacuum_cooling", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "vacuum_cooling")));

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> SHELL_FACTORY =
            TYPES.register("shell_factory", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "shell_factory")));

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> PORT_ASSEMBLY =
            TYPES.register("port_assembly", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "port_assembly")));

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> COAL_GENERATOR =
            TYPES.register(GPCoalGeneratorRecipe.ID, () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                            GPCoalGeneratorRecipe.ID)));

    private GPRecipeTypes() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
