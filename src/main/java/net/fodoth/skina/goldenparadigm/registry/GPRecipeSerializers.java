package net.fodoth.skina.goldenparadigm.registry;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeSerializer;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipeSerializer;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 全部配方序列化器注册。 */
public final class GPRecipeSerializers {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, GoldenParadigm.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> CHEMICAL_REACTION =
            SERIALIZERS.register(GPRecipe.ID, () -> new GPRecipeSerializer(GPRecipeTypes.CHEMICAL_REACTION.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> ADVANCED_REACTION =
            SERIALIZERS.register("advanced_chemical_reaction",
                    () -> new GPRecipeSerializer(GPRecipeTypes.ADVANCED_REACTION.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> VACUUM_COOLING =
            SERIALIZERS.register("vacuum_cooling",
                    () -> new GPRecipeSerializer(GPRecipeTypes.VACUUM_COOLING.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> SHELL_FACTORY =
            SERIALIZERS.register("shell_factory",
                    () -> new GPRecipeSerializer(GPRecipeTypes.SHELL_FACTORY.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> PORT_ASSEMBLY =
            SERIALIZERS.register("port_assembly",
                    () -> new GPRecipeSerializer(GPRecipeTypes.PORT_ASSEMBLY.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPCoalGeneratorRecipeSerializer> COAL_GENERATOR =
            SERIALIZERS.register(GPCoalGeneratorRecipe.ID,
                    () -> new GPCoalGeneratorRecipeSerializer(GPRecipeTypes.COAL_GENERATOR.get()));

    private GPRecipeSerializers() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
