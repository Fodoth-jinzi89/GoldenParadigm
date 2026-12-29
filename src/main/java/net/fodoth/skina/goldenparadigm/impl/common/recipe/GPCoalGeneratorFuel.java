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
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 燃煤发电机的燃料规则：所有熔炉燃料可用，热值按煤炭燃烧时间折算。
 *
 * <p>运行时与 EMI / JEI 共用这里生成 {@link GPCoalGeneratorRecipe}，因此界面显示的
 * 热值、燃烧动画和实际发电量不会彼此偏离。装有可对应流体的桶不再走物品燃料路径，
 * 改由流体输入仓 / 总成供给其流体，按每 1 mB 的热值燃烧；流体燃料没有默认燃烧产物。
 * 其余燃料有燃烧剩余物时输出剩余物，否则输出淡灰色染料。</p>
 */
public final class GPCoalGeneratorFuel {

    /** 原版煤炭的燃烧时间（tick），作为热值折算基准。 */
    public static final int COAL_BURN_TICKS = 1600;
    /** 原版煤炭对应的总热值（FE），与原先的固定煤炭配方一致。 */
    public static final long COAL_FUEL_VALUE = 20480L;

    private static final String RECIPE_NAMESPACE = "goldenparadigm";
    private static final String RECIPE_PREFIX = "coal_generator_fuel/";
    private static final String FLUID_RECIPE_PREFIX = "coal_generator_fluid_fuel/";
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

    /**
     * 为某个具体的燃料栈生成一份动态燃料配方；不是燃料或装有可对应流体的桶时返回
     * {@code null}（后者改走流体燃料）。
     */
    @Nullable
    public static GPCoalGeneratorRecipe recipeFor(ItemStack stack) {
        int burnTicks = burnTime(stack);
        if (burnTicks <= 0 || containedFuelFluid(stack) != null) {
            return null;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return buildRecipe(itemId, remainder(stack), burnTicks);
    }

    /** 为某种流体生成 1 mB 的流体燃料配方；没有可用桶燃料或 CCA 液体燃料时返回 {@code null}。 */
    @Nullable
    public static GPCoalGeneratorRecipe fluidRecipeFor(ResourceLocation fluidId) {
        return fluidRecipeFor(fluidId, null);
    }

    /** 同上，并读取配方管理器里的 CCA 液体燃烧配方（含其它模组添加的同类型配方）。 */
    @Nullable
    public static GPCoalGeneratorRecipe fluidRecipeFor(ResourceLocation fluidId,
                                                       @Nullable RecipeManager manager) {
        ResourceLocation canonicalId = canonicalFluidId(fluidId);
        long heatPerMb = fluidHeatPerMb(canonicalId, manager);
        if (heatPerMb <= 0L) {
            return null;
        }
        return buildFluidRecipe(canonicalId, heatPerMb);
    }

    /** 根据燃料配方 id 还原动态配方；不是燃料配方或燃料已不可用时返回 {@code null}。 */
    @Nullable
    public static GPCoalGeneratorRecipe recipeForId(ResourceLocation recipeId) {
        return recipeForId(recipeId, null);
    }

    /** 同上，流体配方会读取 CCA 液体燃烧配方热值。 */
    @Nullable
    public static GPCoalGeneratorRecipe recipeForId(ResourceLocation recipeId,
                                                    @Nullable RecipeManager manager) {
        ResourceLocation itemId = fuelIdOf(recipeId);
        if (itemId != null) {
            Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
            return item == null ? null : recipeFor(new ItemStack(item));
        }
        ResourceLocation fluidId = fluidIdOf(recipeId);
        if (fluidId != null) {
            return fluidRecipeFor(fluidId, manager);
        }
        return null;
    }

    /** 物品燃料动态配方使用的稳定 id，可从配方还原出燃料物品 id。 */
    public static ResourceLocation recipeId(ResourceLocation fuelId) {
        return ResourceLocation.fromNamespaceAndPath(
                RECIPE_NAMESPACE,
                RECIPE_PREFIX + fuelId.getNamespace() + "/" + fuelId.getPath());
    }

    /** 流体燃料动态配方使用的稳定 id，可从配方还原出流体 id。 */
    public static ResourceLocation fluidRecipeId(ResourceLocation fluidId) {
        return ResourceLocation.fromNamespaceAndPath(
                RECIPE_NAMESPACE,
                FLUID_RECIPE_PREFIX + fluidId.getNamespace() + "/" + fluidId.getPath());
    }

    /** 动态物品燃料配方对应的物品 id；不是本类生成的物品 id 时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation fuelIdOf(ResourceLocation recipeId) {
        if (LEGACY_COAL_RECIPE_ID.equals(recipeId)) {
            return ResourceLocation.fromNamespaceAndPath("minecraft", "coal");
        }
        return parseRecipeId(recipeId, RECIPE_PREFIX);
    }

    /** 动态流体燃料配方对应的流体 id；不是本类生成的流体 id 时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation fluidIdOf(ResourceLocation recipeId) {
        return parseRecipeId(recipeId, FLUID_RECIPE_PREFIX);
    }

    @Nullable
    private static ResourceLocation parseRecipeId(ResourceLocation recipeId, String prefix) {
        if (!RECIPE_NAMESPACE.equals(recipeId.getNamespace())) {
            return null;
        }
        String path = recipeId.getPath();
        if (!path.startsWith(prefix)) {
            return null;
        }
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return null;
        }
        return ResourceLocation.tryBuild(rest.substring(0, slash), rest.substring(slash + 1));
    }

    /** 从配方实例取得稳定 id；配方没有物品或流体输入时返回 {@code null}。 */
    @Nullable
    public static ResourceLocation recipeIdOf(GPCoalGeneratorRecipe recipe) {
        for (GPRecipeStack input : recipe.inputs()) {
            if (input.kind() == GPRecipeStackKind.ITEM) {
                return recipeId(input.id());
            }
            if (input.kind() == GPRecipeStackKind.FLUID) {
                return fluidRecipeId(input.id());
            }
        }
        return null;
    }

    /** 配方是否是以流体为燃料的动态配方。 */
    public static boolean isFluidFuel(GPCoalGeneratorRecipe recipe) {
        return !recipe.inputs().isEmpty()
                && recipe.inputs().getFirst().kind() == GPRecipeStackKind.FLUID;
    }

    /** 燃料的覆盖键：区分同名的物品与流体。 */
    public record FuelKey(GPRecipeStackKind kind, ResourceLocation id) {
    }

    /** 取配方用于覆盖/禁用判定的第一个物品或流体输入；流体 id 归一到静止形式。 */
    @Nullable
    public static FuelKey keyOf(GPCoalGeneratorRecipe recipe) {
        for (GPRecipeStack input : recipe.inputs()) {
            if (input.kind() == GPRecipeStackKind.ITEM) {
                return new FuelKey(GPRecipeStackKind.ITEM, input.id());
            }
            if (input.kind() == GPRecipeStackKind.FLUID) {
                return new FuelKey(GPRecipeStackKind.FLUID, canonicalFluidId(input.id()));
            }
        }
        return null;
    }

    /** 数据包配方已显式覆盖或禁用（含热值 {@code 0}）的全部燃料键。 */
    public static Set<FuelKey> overrideKeys(@Nullable RecipeManager manager) {
        return manager == null
                ? Set.of()
                : overrideKeys(manager.getAllRecipesFor(GPRecipeTypes.COAL_GENERATOR.get()));
    }

    /** 从一组数据包配方中收集已覆盖或禁用的燃料键。 */
    public static Set<FuelKey> overrideKeys(Iterable<RecipeHolder<GPRecipe>> overrides) {
        Set<FuelKey> keys = new HashSet<>();
        for (RecipeHolder<GPRecipe> holder : overrides) {
            if (holder.value() instanceof GPCoalGeneratorRecipe recipe) {
                FuelKey key = keyOf(recipe);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        return keys;
    }

    /**
     * 注册给 EMI / JEI 的全部物品燃料页。
     *
     * <p>数据包配方优先；数据包未覆盖的物品才由枚举注册表自动生成兜底配方。装有可对应
     * 流体的桶由 {@link #fluidFuelRecipes(RecipeManager)} 以流体燃料单独列出。</p>
     */
    public static List<RecipeHolder<GPRecipe>> fuelRecipes(@Nullable RecipeManager manager) {
        return fuelRecipes(manager == null
                ? List.of()
                : manager.getAllRecipesFor(GPRecipeTypes.COAL_GENERATOR.get()));
    }

    /** 以给定数据包配方作为覆盖层生成物品燃料页，自动生成只补未覆盖的燃料。 */
    public static List<RecipeHolder<GPRecipe>> fuelRecipes(
            Iterable<RecipeHolder<GPRecipe>> overrides) {
        Set<FuelKey> overridden = overrideKeys(overrides);
        List<RecipeHolder<GPRecipe>> recipes = new ArrayList<>();
        for (RecipeHolder<GPRecipe> holder : overrides) {
            if (holder.value() instanceof GPCoalGeneratorRecipe recipe
                    && recipe.fuelValue() > 0L && !isFluidFuel(recipe)) {
                recipes.add(holder);
            }
        }
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            GPCoalGeneratorRecipe recipe = recipeFor(stack);
            if (recipe == null) {
                continue;
            }
            FuelKey key = new FuelKey(GPRecipeStackKind.ITEM, BuiltInRegistries.ITEM.getKey(item));
            if (overridden.contains(key)) {
                continue;
            }
            ResourceLocation id = recipeIdOf(recipe);
            if (id != null) {
                recipes.add(new RecipeHolder<>(id, recipe));
            }
        }
        return recipes;
    }

    /** 不带数据包配方时只返回自动生成的物品燃料页。 */
    public static List<RecipeHolder<GPRecipe>> fuelRecipes() {
        return fuelRecipes(List.of());
    }

    /** 注册给 EMI / JEI 的全部流体燃料页：桶燃料与 CCA 液体燃烧配方合并去重。 */
    public static List<RecipeHolder<GPRecipe>> fluidFuelRecipes(@Nullable RecipeManager manager) {
        return fluidFuelRecipesFrom(manager == null
                ? List.of()
                : manager.getAllRecipesFor(GPRecipeTypes.COAL_GENERATOR.get()), manager);
    }

    /** 以给定数据包配方作为覆盖层生成流体燃料页，自动生成只补未覆盖的流体。 */
    public static List<RecipeHolder<GPRecipe>> fluidFuelRecipes(
            Iterable<RecipeHolder<GPRecipe>> overrides) {
        return fluidFuelRecipesFrom(overrides, null);
    }

    private static List<RecipeHolder<GPRecipe>> fluidFuelRecipesFrom(
            Iterable<RecipeHolder<GPRecipe>> overrides, @Nullable RecipeManager manager) {
        Set<FuelKey> overridden = overrideKeys(overrides);
        List<RecipeHolder<GPRecipe>> recipes = new ArrayList<>();
        for (RecipeHolder<GPRecipe> holder : overrides) {
            if (holder.value() instanceof GPCoalGeneratorRecipe recipe
                    && recipe.fuelValue() > 0L && isFluidFuel(recipe)) {
                recipes.add(holder);
            }
        }
        Map<ResourceLocation, Long> heats = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            FluidStack contained = containedFuelFluid(stack);
            if (contained == null || burnTime(stack) <= 0) {
                continue;
            }
            ResourceLocation rawFluidId = BuiltInRegistries.FLUID.getKey(contained.getFluid());
            if (rawFluidId != null) {
                ResourceLocation fluidId = canonicalFluidId(rawFluidId);
                if (!heats.containsKey(fluidId)) {
                    long heat = fluidHeatPerMb(fluidId, null);
                    if (heat > 0L) {
                        heats.put(fluidId, heat);
                    }
                }
            }
        }
        if (manager != null) {
            for (Map.Entry<ResourceLocation, Long> entry
                    : GPLiquidBurningFuel.heatPerMb(manager).entrySet()) {
                ResourceLocation fluidId = canonicalFluidId(entry.getKey());
                heats.merge(fluidId, entry.getValue(), Math::max);
            }
        }
        for (Map.Entry<ResourceLocation, Long> entry : heats.entrySet()) {
            ResourceLocation fluidId = entry.getKey();
            if (overridden.contains(new FuelKey(GPRecipeStackKind.FLUID, fluidId))) {
                continue;
            }
            recipes.add(new RecipeHolder<>(fluidRecipeId(fluidId),
                    buildFluidRecipe(fluidId, entry.getValue())));
        }
        return recipes;
    }

    /** 不带数据包配方时只返回自动生成的流体燃料页。 */
    public static List<RecipeHolder<GPRecipe>> fluidFuelRecipes() {
        return fluidFuelRecipes(List.of());
    }

    private static long fluidHeatPerMb(ResourceLocation fluidId,
                                       @Nullable RecipeManager manager) {
        fluidId = canonicalFluidId(fluidId);
        if (manager != null) {
            Long ccaHeat = GPLiquidBurningFuel.heatPerMb(manager).get(fluidId);
            if (ccaHeat != null) {
                return ccaHeat;
            }
        }
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(fluidId).orElse(null);
        return fluidHeatPerMb(fluid);
    }

    private static long fluidHeatPerMb(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return 0L;
        }
        fluid = stillFluid(fluid);
        Item bucket = fluid.getBucket();
        if (bucket == null || bucket == Items.AIR) {
            return 0L;
        }
        ItemStack stack = new ItemStack(bucket);
        int burnTicks = burnTime(stack);
        if (burnTicks <= 0) {
            return 0L;
        }
        FluidStack contained = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
        if (contained.isEmpty() || stillFluid(contained.getFluid()) != fluid
                || contained.getAmount() <= 0) {
            return 0L;
        }
        return Math.max(1L, fuelValue(burnTicks) / contained.getAmount());
    }

    /** 把流动流体归一到对应的静止（源）流体；已经是静止流体或未知流体时原样返回。 */
    public static Fluid stillFluid(Fluid fluid) {
        if (fluid instanceof FlowingFluid flowing) {
            Fluid source = flowing.getSource();
            if (source != null && source != Fluids.EMPTY) {
                return source;
            }
        }
        return fluid;
    }

    /** 把流体 id 归一到静止（源）流体 id，避免同一流体的 flowing 形式重复注册燃料。 */
    public static ResourceLocation canonicalFluidId(ResourceLocation fluidId) {
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(fluidId).orElse(null);
        if (fluid == null) {
            return fluidId;
        }
        Fluid still = stillFluid(fluid);
        ResourceLocation stillId = BuiltInRegistries.FLUID.getKey(still);
        return stillId == null ? fluidId : stillId;
    }

    @Nullable
    private static FluidStack containedFuelFluid(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Optional<FluidStack> contained = FluidUtil.getFluidContained(stack);
        if (contained.isEmpty() || contained.get().isEmpty()) {
            return null;
        }
        Fluid fluid = contained.get().getFluid();
        if (fluid == Fluids.EMPTY || fluid.getBucket() == null || fluid.getBucket() == Items.AIR) {
            return null;
        }
        return contained.get();
    }

    private static GPCoalGeneratorRecipe buildRecipe(ResourceLocation itemId,
                                                     ItemStack remainder, int burnTicks) {
        GPRecipeStack input = GPRecipeStack.anyComponentsItem(itemId, 1L);
        GPRecipeStack output = GPRecipeStack.item(remainder.copyWithCount(1));
        return new GPCoalGeneratorRecipe(List.of(input), List.of(output),
                fuelValue(burnTicks), GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
    }

    private static GPCoalGeneratorRecipe buildFluidRecipe(ResourceLocation fluidId, long heatPerMb) {
        GPRecipeStack input = new GPRecipeStack(GPRecipeStackKind.FLUID, fluidId, 1L, null);
        return new GPCoalGeneratorRecipe(List.of(input), List.of(),
                heatPerMb, GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
    }
}
