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
 * 化学釜反应的配方类型与序列化器。
 *
 * <p>由 compat 包注册，所以没装 {@code avaritia_more_items} 时这里完全不会被触碰——配方实现了
 * 原实现的接口，否则根本解析不了。</p>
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

    // 声明在 TYPE 之后：序列化器要引用它，而字段初始化式不能前向引用。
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
