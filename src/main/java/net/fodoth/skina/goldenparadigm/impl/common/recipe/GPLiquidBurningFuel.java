package net.fodoth.skina.goldenparadigm.impl.common.recipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 读取 Create Crafts &amp; Additions 的 {@code createaddition:liquid_burning} 配方，
 * 供燃煤发电机作为流体燃料兜底来源。
 *
 * <p>CCA 是可选模组，本类不直接引用其类；配方本身由 RecipeManager 按配方类型取出，
 * 再通过反射调用 {@code getBurnTime()}、{@code isSuperheated()} 与
 * {@code getFluidInput()}。这样其它模组向同一配方类型添加的烈焰人燃烧室流体燃料
 * 也会自然出现在列表里。</p>
 *
 * <p>热值以 1000 mB 熔岩 = 256000 FE 为基准，并按 1000 mB 熔岩燃烧 16 分钟
 * （19200 tick）折算其它燃料；熔岩自身固定为 256 FE / 1 mB。超级加热的燃料热值 x4。</p>
 */
public final class GPLiquidBurningFuel {

    private static final ResourceLocation RECIPE_TYPE_ID =
            ResourceLocation.fromNamespaceAndPath("createaddition", "liquid_burning");
    private static final ResourceLocation LAVA_ID =
            ResourceLocation.fromNamespaceAndPath("minecraft", "lava");
    private static final int BUCKET_MB = 1000;
    private static final long LAVA_FE_PER_BUCKET = 256000L;
    private static final long LAVA_BURN_TICKS = 16L * 60L * 20L;
    private static final long SUPERHEATED_MULTIPLIER = 4L;

    private record RawFuel(ResourceLocation fluidId, int amount, int burnTime,
                           boolean superheated) {
    }

    private GPLiquidBurningFuel() {
    }

    /**
     * 返回所有 CCA 液体燃料按 1 mB 计算的热值（FE）。没有 CCA 或配方为空时返回空表。
     */
    public static Map<ResourceLocation, Long> heatPerMb(@Nullable RecipeManager manager) {
        if (manager == null) {
            return Map.of();
        }
        RecipeType<?> recipeType = BuiltInRegistries.RECIPE_TYPE
                .getOptional(RECIPE_TYPE_ID).orElse(null);
        if (recipeType == null) {
            return Map.of();
        }
        List<RawFuel> raw = new ArrayList<>();
        for (RecipeHolder<?> holder : getAllRecipes(manager, recipeType)) {
            readRecipe(holder.value(), raw);
        }
        if (raw.isEmpty()) {
            return Map.of();
        }

        Map<ResourceLocation, Long> heats = new LinkedHashMap<>();
        for (RawFuel fuel : raw) {
            if (fuel.amount() <= 0 || fuel.burnTime() <= 0) {
                continue;
            }
            long multiplier = fuel.superheated() ? SUPERHEATED_MULTIPLIER : 1L;
            long heat;
            if (LAVA_ID.equals(fuel.fluidId())) {
                heat = (LAVA_FE_PER_BUCKET / BUCKET_MB) * multiplier;
            } else {
                // 基准：1000 mB 熔岩 = 16 min = 256000 FE；其它燃料按 burn_time 比例折算，
                // 输入量按每 1000 mB 归一化。
                long numerator = (LAVA_FE_PER_BUCKET / BUCKET_MB) * BUCKET_MB
                        * fuel.burnTime() * multiplier;
                long denominator = (long) fuel.amount() * LAVA_BURN_TICKS;
                heat = Math.max(1L, numerator / denominator);
            }
            heats.merge(fuel.fluidId(), heat, Math::max);
        }
        return heats;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<? extends RecipeHolder<?>> getAllRecipes(RecipeManager manager,
                                                                  RecipeType<?> recipeType) {
        return manager.getAllRecipesFor((RecipeType) recipeType);
    }

    private static void readRecipe(Recipe<?> recipe, List<RawFuel> out) {
        try {
            Object input = method(recipe, "getFluidInput").invoke(recipe);
            if (!(input instanceof SizedFluidIngredient ingredient)) {
                return;
            }
            int burnTime = ((Integer) method(recipe, "getBurnTime").invoke(recipe));
            if (burnTime <= 0) {
                return;
            }
            boolean superheated = (Boolean) method(recipe, "isSuperheated").invoke(recipe);
            int amount = ingredient.amount();
            for (FluidStack stack : ingredient.getFluids()) {
                if (stack.isEmpty()) {
                    continue;
                }
                Fluid fluid = GPCoalGeneratorFuel.stillFluid(stack.getFluid());
                if (fluid == Fluids.EMPTY) {
                    continue;
                }
                ResourceLocation fluidId = BuiltInRegistries.FLUID.getKey(fluid);
                if (fluidId != null) {
                    out.add(new RawFuel(fluidId, amount, burnTime, superheated));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // 可选模组版本变化或配方结构不符时跳过该条，不影响自动兜底与其它配方。
        }
    }

    private static Method method(Recipe<?> recipe, String name) throws NoSuchMethodException {
        return recipe.getClass().getMethod(name);
    }
}
