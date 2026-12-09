package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 真空冷冻机自己的配方类型。 */
public final class GPVacuumCoolingRecipes {

    public static final String DIRECTORY = "vacuum_cooling";

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, GoldenParadigm.MODID);
    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, GoldenParadigm.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<GPChemicalReactionRecipe>> TYPE =
            TYPES.register(DIRECTORY, () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, DIRECTORY)));

    public static final DeferredHolder<RecipeSerializer<?>,
            GPChemicalReactionRecipe.Serializer> SERIALIZER =
            SERIALIZERS.register(DIRECTORY,
                    () -> new GPChemicalReactionRecipe.Serializer(TYPE.get()));

    private GPVacuumCoolingRecipes() {
    }

    public static void register(IEventBus eventBus) {
        SERIALIZERS.register(eventBus);
        TYPES.register(eventBus);
    }
}
