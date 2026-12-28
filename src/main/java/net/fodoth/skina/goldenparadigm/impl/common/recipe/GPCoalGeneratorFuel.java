package net.fodoth.skina.goldenparadigm.impl.common.recipe;

import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeSerializers;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 燃煤发电机的燃料规则：所有熔炉燃料可用，热值按煤炭燃烧时间折算。
 *
 * <p>运行时与 EMI / JEI 共用这里生成 {@link GPCoalGeneratorRecipe}，因此界面显示的
 * 热值、燃烧动画和实际发电量不会彼此偏离。拥有燃烧剩余物的燃料（例如熔岩桶）产出其剩余物，
 * 其余燃料统一产出淡灰色染料。</p>
 */
public final class GPCoalGeneratorFuel {

    /** 原版煤炭的燃烧时间（tick），作为热值折算基准。 */
    public static final int COAL_BURN_TICKS = 1600;
    /** 原版煤炭对应的总热值（FE），与原先的固定煤炭配方一致。 */
    public static final long COAL_FUEL_VALUE = 20480L;

    private static final String RECIPE_NAMESPACE = "goldenparadigm";
    private static final String RECIPE_PREFIX = "coal_generator_fuel/";
    /** 旧版静态煤炭配方 id，保留映射使旧存档的锁定与进行中燃料能继续解析。 */
    private static final ResourceLocation LEGACY_COAL_RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath(RECIPE_NAMESPACE, "coal_generator/coal");

    private GPCoalGeneratorFuel() {
    }

    /** 一份燃料在熔炉中的燃烧时间；不是燃料时为 0。 */
    public static int burnTime(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        return Math.max(0, stack.getBurnTime(null));
    }

    /** 按煤炭的燃烧时间折算热值（FE）；燃烧时间不是正数时返回 0。 */
    public static long fuelValue(int burnTicks) {
        if (burnTicks <= 0) {
            return 0L;
        }
        return (long) burnTicks * COAL_FUEL_VALUE / COAL_BURN_TICKS;
    }

    /** 一份熔炉燃料的燃烧剩余物；没有剩余物时返回一份淡灰色染料。 */
    public static ItemStack remainder(ItemStack stack) {
        ItemStack remainder = stack.getCraftingRemainingItem();
        return remainder.isEmpty()
                ? new ItemStack(Items.LIGHT_GRAY_DYE)
                : remainder.copyWithCount(1);
    }

    /** 为某个具体的燃料栈生成一份动态燃料配方；不是燃料时返回 {@code null}。 */
    @Nullable
    public static GPCoalGeneratorRecipe recipeFor(ItemStack stack) {
        int burnTicks = burnTime(stack);
        if (burnTicks <= 0) {
            return null;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return buildRecipe(itemId, remainder(stack), burnTicks);
    }

    /** 根据燃料配方 id 还原动态配方；不是燃料配方或物品已不可燃时返回 {@code null}。 */
    @Nullable
    public static GPCoalGeneratorRecipe recipeForId(ResourceLocation recipeId) {
        ResourceLocation itemId = fuelIdOf(recipeId);
        if (itemId == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
        if (item == null) {
            return null;
        }
        return recipeFor(new ItemStack(item));
    }

    /** 动态配方使用的稳定 id，可从配方还原出燃料物品 id。 */
    public static ResourceLocation recipeId(ResourceLocation fuelId) {
        return ResourceLocation.fromNamespaceAndPath(
                RECIPE_NAMESPACE,
                RECIPE_PREFIX + fuelId.getNamespace() + "/" + fuelId.getPath());
    }

    /** 动态配方对应的燃料物品 id；不是本类生成的 id 时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation fuelIdOf(ResourceLocation recipeId) {
        if (LEGACY_COAL_RECIPE_ID.equals(recipeId)) {
            return ResourceLocation.fromNamespaceAndPath("minecraft", "coal");
        }
        if (!RECIPE_NAMESPACE.equals(recipeId.getNamespace())) {
            return null;
        }
        String path = recipeId.getPath();
        if (!path.startsWith(RECIPE_PREFIX)) {
            return null;
        }
        String rest = path.substring(RECIPE_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return null;
        }
        return ResourceLocation.tryBuild(rest.substring(0, slash), rest.substring(slash + 1));
    }

    /** 从配方实例取得稳定 id；配方没有物品输入时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation recipeIdOf(GPCoalGeneratorRecipe recipe) {
        for (GPRecipeStack input : recipe.inputs()) {
            if (input.kind() == GPRecipeStackKind.ITEM) {
                return recipeId(input.id());
            }
        }
        return null;
    }

    /**
     * 注册给 EMI / JEI 的全部动态燃料页。
     *
     * <p>枚举注册表里的每个物品并询问其默认栈的熔炉燃烧时间，因此原版、模组以及
     * 数据包/事件追加的燃料都会出现在同一份列表里。</p>
     */
    public static List<RecipeHolder<GPRecipe>> fuelRecipes() {
        List<RecipeHolder<GPRecipe>> recipes = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            GPCoalGeneratorRecipe recipe = recipeFor(stack);
            if (recipe == null) {
                continue;
            }
            ResourceLocation id = recipeIdOf(recipe);
            if (id != null) {
                recipes.add(new RecipeHolder<>(id, recipe));
            }
        }
        return recipes;
    }

    private static GPCoalGeneratorRecipe buildRecipe(ResourceLocation itemId,
                                                     ItemStack remainder, int burnTicks) {
        GPRecipeStack input = GPRecipeStack.anyComponentsItem(itemId, 1L);
        GPRecipeStack output = GPRecipeStack.item(remainder.copyWithCount(1));
        return new GPCoalGeneratorRecipe(List.of(input), List.of(output),
                fuelValue(burnTicks), GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
    }
}
