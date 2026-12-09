package net.fodoth.skina.goldenparadigm.registry;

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

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipe.Serializer> CHEMICAL_REACTION =
            SERIALIZERS.register(GPRecipe.ID, () -> new GPRecipe.Serializer(GPRecipeTypes.CHEMICAL_REACTION.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipe.Serializer> ADVANCED_REACTION =
            SERIALIZERS.register("advanced_chemical_reaction",
                    () -> new GPRecipe.Serializer(GPRecipeTypes.ADVANCED_REACTION.get()));

    public static final DeferredHolder<RecipeSerializer<?>, GPRecipe.Serializer> VACUUM_COOLING =
            SERIALIZERS.register("vacuum_cooling",
                    () -> new GPRecipe.Serializer(GPRecipeTypes.VACUUM_COOLING.get()));

    private GPRecipeSerializers() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
