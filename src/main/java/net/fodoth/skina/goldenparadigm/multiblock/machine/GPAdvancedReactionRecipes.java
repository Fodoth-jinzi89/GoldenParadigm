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

/**
 * 进阶反应釜自己的配方类型。
 *
 * <p>类型独立、序列化器共用：JSON 形状与基础釜一致，但数据包可以只瞄准其中一台。</p>
 */
public final class GPAdvancedReactionRecipes {

    public static final String DIRECTORY = "advanced_chemical_reaction";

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

    private GPAdvancedReactionRecipes() {
    }

    public static void register(IEventBus eventBus) {
        SERIALIZERS.register(eventBus);
        TYPES.register(eventBus);
    }
}
