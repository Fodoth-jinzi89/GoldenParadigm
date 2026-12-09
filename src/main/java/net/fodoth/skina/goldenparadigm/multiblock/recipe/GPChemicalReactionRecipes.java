package net.fodoth.skina.goldenparadigm.multiblock.recipe;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Recipe type and serializer for the chemical kettle's reactions.
 *
 * <p>Registered from the compat package, so nothing here is touched unless
 * {@code avaritia_more_items} is installed — the recipe implements 原实现的 interface, which would not
 * resolve otherwise.</p>
 */
public final class GPChemicalReactionRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, GoldenParadigm.MODID);

    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, GoldenParadigm.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPChemicalReactionRecipe>> TYPE =
            TYPES.register(GPChemicalReactionRecipe.ID,
                    () -> RecipeType.simple(
                            ResourceLocation.fromNamespaceAndPath(
                                    GoldenParadigm.MODID, GPChemicalReactionRecipe.ID)));

    // Declared after TYPE: the serializer names it, and a field initialiser may not forward-reference.
    public static final DeferredHolder<RecipeSerializer<?>,
            GPChemicalReactionRecipe.Serializer> SERIALIZER =
            SERIALIZERS.register(GPChemicalReactionRecipe.ID,
                    () -> new GPChemicalReactionRecipe.Serializer(TYPE.get()));

    private GPChemicalReactionRecipes() {
    }

    public static void register(IEventBus eventBus) {
        SERIALIZERS.register(eventBus);
        TYPES.register(eventBus);
    }
}
