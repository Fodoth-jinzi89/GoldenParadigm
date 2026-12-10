package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 化学釜执行的一次反应。
 *
 * <p>原实现为自己的机器（压缩机、辊压机……）提供了配方类型，却没有通用反应，所以化学釜自带一套。
 * 让配方能被原实现多方块使用的那几个方法——{@code matches}、{@code assemble}、
 * {@code getResultItem}——在 {@link IGPRecipe} 上已有可用默认实现，这里只提供数据与时间。</p>
 *
 * <p>两侧都是 {@link GPRecipeStack} 的普通列表，因此任意数量的物品、流体、Mekanism 化学品
 * 与其他 AE key 都能出现在任一侧。原实现自己的接口只认物品与流体，所以 {@link #getItemInputs()}
 * 之类只暴露对应的子集，机器自己的 tick 路径读完整列表。</p>
 *
 * <p>能量按 tick 扣除，不是预先扣：{@code processingTime} 是合成持续的 tick 数，
 * {@code energyPerTick} 在每个 tick 从输入仓取。总成本即 {@code processingTime * energyPerTick}。</p>
 */
public class GPRecipe implements IGPRecipe {

    public static final String ID = "chemical_reaction";

    private final List<GPRecipeStack> inputs;
    private final List<GPRecipeStack> outputs;
    private final int processingTime;
    private final int energyPerTick;

    /** 该反应所属的模式；{@link #ANY_MODE} 匹配所有端口模式。 */
    private final int mode;

    /**
     * 该实例所属的配方类型。
     *
     * <p>是携带而来而不是写死：高级化学釜复用了这个类，固定类型会把每个高级配方都归到基础类型下——
     * 高级页空空如也，基础页却列出机器跑不了的配方。</p>
     */
    private final RecipeType<?> type;

    /**
     * 构造该实例的序列化器。
     *
     * <p>原因同 {@link #type}：两个注册表各有自己的序列化器实例，而 {@code getSerializer()}
     * 正是游戏写回配方持有者的依据。写死答案会让高级配方声称自己属于基础序列化器。</p>
     */
    private final RecipeSerializer<?> serializer;

    /** 通配模式：带此模式的配方在任何端口模式下都可运行。 */
    public static final int ANY_MODE = 0;

    /**
     * 唯一构造入口：类型与序列化器都由调用方带入。
     *
     * <p>曾经另有两个便利构造，它们在内部去取 {@code GPRecipeTypes} / {@code GPRecipeSerializers}，
     * 于是本类必须 import 注册表包——一个纯数据类被迫依赖实现侧。既然全仓没有一处调用它们
     * （配方只经 {@link GPRecipeSerializer} 解析出来），那两个构造与注册表依赖一并删除；类型与序列化器
     * 本来就只能由注册它们的人给出，写死答案只会让高级配方声称自己属于基础序列化器。</p>
     */
    public GPRecipe(List<GPRecipeStack> inputs,
                    List<GPRecipeStack> outputs,
                    int processingTime,
                    int energyPerTick,
                    int mode,
                    RecipeType<?> type,
                    RecipeSerializer<?> serializer) {
        this.inputs = List.copyOf(inputs);
        this.outputs = List.copyOf(outputs);
        this.processingTime = processingTime;
        this.energyPerTick = energyPerTick;
        this.mode = mode;
        this.type = type;
        this.serializer = serializer;
    }

    /**
     * 该反应所属的模式。
     *
     * <p>端口声明自己服务于哪些模式，机器按端口排序依次处理这些模式。标记 {@link #ANY_MODE}
     * 的配方跳过这一排序，在任何模式下都可用。</p>
     */
    public int mode() {
        return this.mode;
    }

    /** 全部输入，不分种类。 */
    public List<GPRecipeStack> inputs() {
        return this.inputs;
    }

    /** 全部输出，不分种类。 */
    public List<GPRecipeStack> outputs() {
        return this.outputs;
    }

    /** 整次运行抽取的总能量。 */
    public long totalEnergy() {
        return (long) this.processingTime * (long) this.energyPerTick;
    }

    // --- 原实现的仅物品/流体视图 -------------------------------------------------------------
    //
    // 基础接口早于额外种类出现，原实现自己的匹配器与端口代码读的就是它。这里只汇报对应的子集，
    // 免得下游看到处理不了的栈；机器 tick 路径直接用 inputs()/outputs()。

    @Override
    public List<ItemStack> getItemInputs() {
        return this.inputs.stream()
                .filter(stack -> stack.kind() == GPRecipeStackKind.ITEM)
                .map(GPRecipeStack::toItemStack)
                .toList();
    }

    @Override
    public List<FluidStack> getFluidInputs() {
        return this.inputs.stream()
                .filter(stack -> stack.kind() == GPRecipeStackKind.FLUID)
                .map(GPRecipeStack::toFluidStack)
                .toList();
    }

    @Override
    public List<ItemStack> getItemOutputs() {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPRecipeStackKind.ITEM)
                .map(GPRecipeStack::toItemStack)
                .toList();
    }

    @Override
    public List<FluidStack> getFluidOutputs() {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPRecipeStackKind.FLUID)
                .map(GPRecipeStack::toFluidStack)
                .toList();
    }

    @Override
    public int getProcessingTime() {
        return this.processingTime;
    }

    @Override
    public int getEnergyPerTick() {
        return this.energyPerTick;
    }

    /** 展平后的原料，供 JEI/EMI 与原实现自己的记账枚举物品输入。 */
    @Override
    public @NotNull NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> ingredients = NonNullList.create();
        for (GPRecipeStack stack : this.inputs) {
            if (stack.kind() != GPRecipeStackKind.ITEM) {
                continue;
            }
            ItemStack item = stack.toItemStack();
            if (!item.isEmpty()) {
                // 一个栈就代表它自己；重复展开只会让原料计数虚高，而不改变配方接受什么。
                ingredients.add(Ingredient.of(item.getItem()));
            }
        }
        return ingredients;
    }

    @Override
    public boolean matches(GPRecipeInput input, @Nullable Level level) {
        // 用自己的匹配而不是原实现的：反应可能只按 id 指认物品（用过的冷却剂单元），
        // 精确组件比较永远找不到它。数量、未满的端口与流体都由 GPReactionMatcher 处理。
        return GPRecipeMatcher.plan(this.inputs, 1L, input.getItems()) != null
                && GPRecipeMatcher.matchesFluids(this.inputs, 1L, input.getFluids());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return IGPRecipe.super.canCraftInDimensions(width, height);
    }

    @Override
    public @NotNull ItemStack assemble(GPRecipeInput input, HolderLookup.Provider registries) {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPRecipeStackKind.ITEM)
                .map(GPRecipeStack::toItemStack)
                .findFirst()
                .orElse(ItemStack.EMPTY);
    }

    @Override
    public @NotNull ItemStack getResultItem(HolderLookup.Provider registries) {
        return assemble(GPRecipeInput.EMPTY, registries);
    }

    @Override
    public @NotNull RecipeSerializer<?> getSerializer() {
        return this.serializer;
    }

    @Override
    public @NotNull RecipeType<?> getType() {
        return this.type;
    }
}
