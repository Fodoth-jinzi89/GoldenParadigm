package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

/**
 * 反应的一端：一个与种类无关的栈，可以是物品、流体、Mekanism 化学品或其他 AE key。
 *
 * <p>配方类位于本模组的 API 包里，而可选模组的兼容代码在实现侧，因此这里必须在没有
 * Mekanism 或 AE2 的世界也能加载。点名 {@code ChemicalStack} 或 {@code AEKey} 会让类加载
 * 直接失败，所以只存注册表 id 与一份原始 NBT tag；在客户端与机器里再把它们变成真正的栈，
 * 那里的可选模组已确定存在。</p>
 *
 * <p>每个条目用字段名声明自己的种类，数据包因此可读：</p>
 * <pre>
 * {"item": "minecraft:iron_ingot", "count": 4}
 * {"fluid": "minecraft:water", "amount": 1000}
 * {"chemical": "mekanism:oxygen", "amount": 500}
 * {"ae": {"key": {...}, "amount": 8}}
 * {"item": "minecraft:wither_skeleton_skull", "count": 3, "chance": 0.8}
 * </pre>
 *
 * <p>{@code chance} 是该条目参与一次运行的概率，取值 {@code [0, 1]}，省略即为 {@code 1}。
 * 在输入端它决定该条目是否<em>被消耗</em>——它仍须存在才能开合成，所以 {@code 0} 概率的条目
 * 相当于催化剂。在输出端它决定该条目是否产出。掷点每次运行一次并覆盖其所有份数，这正是让一个批次
 * 不至于变成 100 次独立赌博的原因。</p>
 */
public record GPRecipeStack(GPRecipeStackKind kind, ResourceLocation id, long amount,
                            @Nullable CompoundTag tag, double chance) {

    private static final String FIELD_ITEM = "item";
    private static final String FIELD_FLUID = "fluid";
    private static final String FIELD_CHEMICAL = "chemical";
    private static final String FIELD_ESSENTIA = "essentia";
    private static final String FIELD_AE = "ae";
    private static final String FIELD_COUNT = "count";
    private static final String FIELD_AMOUNT = "amount";
    private static final String FIELD_KEY = "key";
    private static final String FIELD_CHANCE = "chance";

    /**
     * 把物品条目标记为只按 id 匹配，忽略数据组件。
     *
     * <p>放在既有的 tag 槽里而不是做成 record 组件，线路格式与所有构造函数因此保持原样。
     * 该标志只对物品读取。</p>
     *
     * <p>用途：用过的反应堆冷却剂单元与全新单元只差一个储热组件，精确组件匹配永远无法接受
     * “任意磨损”。修复此类物品的配方用 {@code "any_components": true} 索取它，并给出干净输出。</p>
     */
    private static final String FIELD_ANY_COMPONENTS = "any_components";
    private static final String TAG_ANY_COMPONENTS = "goldenparadigm:any_components";

    /**
     * 把物品的数据组件装进条目的 tag 槽。
     *
     * <p>同一个槽里已放有 {@link #TAG_ANY_COMPONENTS}，所以两者分键存放：配方不会同时设置二者，
     * 端口的快照只会设置这一个。</p>
     */
    private static final String TAG_COMPONENTS = "goldenparadigm:components";

    /** AE 条目的占位 id：AE key 的身份写在自身的 NBT tag 里。 */
    public static final ResourceLocation AE_PLACEHOLDER_ID =
            ResourceLocation.fromNamespaceAndPath("ae2", "generic");

    /**
     * 读取当前出现的那一个种类字段。
     *
     * <p>手写而不用 {@code Codec.mapEither}：记录形态必须能编码回它被读取时的形状，而 either 链
     * 总是经它的第一个分支编码。</p>
     */
    public static final MapCodec<GPRecipeStack> MAP_CODEC = new MapCodec<>() {

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.of(FIELD_ITEM, FIELD_FLUID, FIELD_CHEMICAL, FIELD_ESSENTIA, FIELD_AE)
                    .map(ops::createString);
        }

        @Override
        public <T> DataResult<GPRecipeStack> decode(DynamicOps<T> ops, MapLike<T> input) {
            if (input.get(FIELD_ITEM) != null) {
                return decodeSimple(ops, input.get(FIELD_ITEM), input, GPRecipeStackKind.ITEM);
            }
            if (input.get(FIELD_FLUID) != null) {
                return decodeSimple(ops, input.get(FIELD_FLUID), input, GPRecipeStackKind.FLUID);
            }
            if (input.get(FIELD_CHEMICAL) != null) {
                return decodeSimple(ops, input.get(FIELD_CHEMICAL), input, GPRecipeStackKind.CHEMICAL);
            }
            if (input.get(FIELD_ESSENTIA) != null) {
                return decodeSimple(ops, input.get(FIELD_ESSENTIA), input, GPRecipeStackKind.ESSENTIA);
            }
            if (input.get(FIELD_AE) != null) {
                return decodeAe(ops, input.get(FIELD_AE));
            }
            return DataResult.error(() -> "reaction stack needs one of " + FIELD_ITEM + "/"
                    + FIELD_FLUID + "/" + FIELD_CHEMICAL + "/" + FIELD_ESSENTIA + "/" + FIELD_AE);
        }

        private <T> DataResult<GPRecipeStack> decodeSimple(
                DynamicOps<T> ops, T idElement, MapLike<T> input, GPRecipeStackKind kind) {
            // 物品以整件计数，故读 "count"；大批量种类读 "amount"。
            boolean counted = kind == GPRecipeStackKind.ITEM;
            long fallback = counted ? 1L : 1000L;
            T sizeElement = input.get(counted ? FIELD_COUNT : FIELD_AMOUNT);

            DataResult<ResourceLocation> id = ResourceLocation.CODEC.parse(ops, idElement);
            DataResult<Long> size = Codec.LONG.parse(ops,
                    sizeElement == null ? ops.createLong(fallback) : sizeElement);

            // 缺失的物品/流体必须让整条配方解析失败，而不是留下一个空槽继续半加载：
            // 机器永远匹配不上、页面也只会显示半个配方。
            ResourceLocation value = id.result().orElse(null);
            if (value == null) {
                return DataResult.error(() -> "reaction stack names an invalid id");
            }
            if (kind == GPRecipeStackKind.ITEM && BuiltInRegistries.ITEM
                    .getOptional(value).isEmpty()) {
                return DataResult.error(() -> "reaction names unknown item " + value);
            }
            if (kind == GPRecipeStackKind.FLUID && BuiltInRegistries.FLUID
                    .getOptional(value).isEmpty()) {
                return DataResult.error(() -> "reaction names unknown fluid " + value);
            }

            // 只有物品携带组件，所以该标志对大批量种类无意义；在那里忽略它，可避免多余的字段
            // 悄悄改变流体的匹配方式。
            boolean anyComponents = counted && isAnyComponents(ops, input);
            double chance = readChance(ops, input);

            return size.map(count -> new GPRecipeStack(kind, value, count,
                    anyComponents ? anyComponentsTag() : null, chance));
        }

        /** 读取 {@code chance} 字段，缺失时按必定参与处理。 */
        private static <T> double readChance(DynamicOps<T> ops, MapLike<T> input) {
            T element = input.get(FIELD_CHANCE);
            if (element == null) {
                return 1.0D;
            }
            return Codec.DOUBLE.parse(ops, element).result().orElse(1.0D);
        }

        /** 读取 {@code any_components} 标志，缺失时容忍。 */
        private static <T> boolean isAnyComponents(DynamicOps<T> ops, MapLike<T> input) {
            T element = input.get(FIELD_ANY_COMPONENTS);
            if (element == null) {
                return false;
            }
            return Codec.BOOL.parse(ops, element).result().orElse(false);
        }

        /** 仅按组件匹配的条目存进 tag 槽的标记。 */
        private static CompoundTag anyComponentsTag() {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean(TAG_ANY_COMPONENTS, true);
            return tag;
        }

        private <T> DataResult<GPRecipeStack> decodeAe(DynamicOps<T> ops, T element) {
            DataResult<CompoundTag> object = CompoundTag.CODEC.parse(ops, element);
            return object.flatMap(tag1 -> {
                if (!tag1.contains(FIELD_KEY)) {
                    return DataResult.error(() -> FIELD_AE + " needs a " + FIELD_KEY + " tag");
                }

                long size = tag1.contains(FIELD_AMOUNT) ? tag1.getLong(FIELD_AMOUNT) : 1L;
                double chance = tag1.contains(FIELD_CHANCE) ? tag1.getDouble(FIELD_CHANCE) : 1.0D;
                return DataResult.success(new GPRecipeStack(
                        GPRecipeStackKind.AE, AE_PLACEHOLDER_ID, Math.max(1L, size), tag1.getCompound(FIELD_KEY),
                        chance));
            });
        }

        @Override
        public <T> RecordBuilder<T> encode(GPRecipeStack stack, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            // 只在不是默认值时才写，这样从未启用过它的配方保持原有的确切形状。
            if (stack.chance() < 1.0D) {
                prefix.add(FIELD_CHANCE, Codec.DOUBLE.encodeStart(ops, stack.chance()));
            }
            switch (stack.kind()) {
                case ITEM -> {
                    prefix.add(FIELD_ITEM, ResourceLocation.CODEC.encodeStart(ops, stack.id()));
                    prefix.add(FIELD_COUNT, Codec.LONG.encodeStart(ops, stack.amount()));
                    if (stack.anyComponents()) {
                        prefix.add(FIELD_ANY_COMPONENTS, Codec.BOOL.encodeStart(ops, true));
                    }
                    // 端口快照携带真实组件；必须写回，否则条目会被编码成普通栈，窗口里显示成全新零件。
                    CompoundTag extra = stack.tag();
                    if (extra != null
                            && extra.get(TAG_COMPONENTS) instanceof CompoundTag components) {
                        prefix.add(TAG_COMPONENTS,
                                CompoundTag.CODEC.encodeStart(ops, components));
                    }
                }
                case FLUID -> {
                    prefix.add(FIELD_FLUID, ResourceLocation.CODEC.encodeStart(ops, stack.id()));
                    prefix.add(FIELD_AMOUNT, Codec.LONG.encodeStart(ops, stack.amount()));
                }
                case CHEMICAL -> {
                    prefix.add(FIELD_CHEMICAL, ResourceLocation.CODEC.encodeStart(ops, stack.id()));
                    prefix.add(FIELD_AMOUNT, Codec.LONG.encodeStart(ops, stack.amount()));
                }
                case ESSENTIA -> {
                    prefix.add(FIELD_ESSENTIA, ResourceLocation.CODEC.encodeStart(ops, stack.id()));
                    prefix.add(FIELD_AMOUNT, Codec.LONG.encodeStart(ops, stack.amount()));
                }
                case AE -> {
                    CompoundTag wrapper = new CompoundTag();
                    if (stack.tag() != null) {
                        wrapper.put(FIELD_KEY, stack.tag());
                    }
                    wrapper.putLong(FIELD_AMOUNT, stack.amount());
                    prefix.add(FIELD_AE, CompoundTag.CODEC.encodeStart(ops, wrapper));
                }
            }
            return prefix;
        }
    };

    public static final Codec<GPRecipeStack> CODEC = MAP_CODEC.codec();

    /**
     * 线路形态。
     *
     * <p>刻意做成扁平编码：record 小且封闭，手写编解码器也避免 AE tag 把 AE2 自己的流式编解码器
     * 拉进来（那会让这个类依赖连接两端都装了 AE2）。</p>
     *
     * <p>类型参数用普通的 {@code FriendlyByteBuf} 而非 {@code RegistryFriendlyByteBuf}：这里没有
     * 任何东西经注册表解析，而更窄的类型正是 {@code FriendlyByteBuf#readList} /
     * {@code writeCollection} 接受的。</p>
     */
    public static final StreamCodec<FriendlyByteBuf, GPRecipeStack> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull GPRecipeStack decode(FriendlyByteBuf buffer) {
                    GPRecipeStackKind kind = buffer.readEnum(GPRecipeStackKind.class);
                    ResourceLocation id = buffer.readResourceLocation();
                    long amount = buffer.readVarLong();
                    CompoundTag tag = buffer.readNbt();
                    double chance = buffer.readDouble();
                    return new GPRecipeStack(kind, id, amount, tag, chance);
                }

                @Override
                public void encode(FriendlyByteBuf buffer, GPRecipeStack stack) {
                    buffer.writeEnum(stack.kind());
                    buffer.writeResourceLocation(stack.id());
                    buffer.writeVarLong(stack.amount());
                    buffer.writeNbt(stack.tag());
                    buffer.writeDouble(stack.chance());
                }
            };

    public GPRecipeStack {
        // 数据包是手写的，所以数量不合法时就夹紧而不是抛异常：抛出去会让整个配方文件失效，
        // 并从查看器里悄悄消失。
        if (amount <= 0) {
            amount = 1L;
        }
        // 概率同理。NaN 按“必定”读而不是按零：缺失或畸形的字段，不能把一条写好的原料悄悄变成免费的。
        if (Double.isNaN(chance)) {
            chance = 1.0D;
        } else if (chance < 0.0D) {
            chance = 0.0D;
        } else if (chance > 1.0D) {
            chance = 1.0D;
        }
    }

    /** 必定参与的条目，也就是概率字段出现之前所有调用方使用的形状。 */
    public GPRecipeStack(GPRecipeStackKind kind, ResourceLocation id, long amount,
                         @Nullable CompoundTag tag) {
        this(kind, id, amount, tag, 1.0D);
    }

    /** 该栈点名的物品；属于其他种类或 id 未知时返回 {@code null}。 */
    public Item item() {
        if (this.kind != GPRecipeStackKind.ITEM) {
            return null;
        }
        return BuiltInRegistries.ITEM.getOptional(this.id).orElse(null);
    }

    /**
     * 该物品条目是否只按 id 匹配、忽略数据组件。
     *
     * <p>非物品种类永远为假：它们没有可忽略的组件。</p>
     */
    public boolean anyComponents() {
        return this.kind == GPRecipeStackKind.ITEM
                && this.tag != null
                && this.tag.getBoolean(TAG_ANY_COMPONENTS);
    }

    /**
     * 给定一次掷点，该条目是否参与本次运行。
     *
     * <p>掷点必须在每次运行时只做一次，并由其所有份数共用——这才让十连要么消耗全部十份的量、
     * 要么一份都不消耗，而不是十次独立赌博。因此调用方掷一次并把结果往下传，而不是逐份调用这里。</p>
     */
    public boolean joins(double roll) {
        return this.chance >= 1.0D || roll < this.chance;
    }

    /** 其余不变、只改概率的同一形状条目。 */
    public GPRecipeStack withChance(double newChance) {
        return new GPRecipeStack(this.kind, this.id, this.amount, this.tag, newChance);
    }

    /**
     * 该栈点名的要素标签，例如 {@code aer}；其他种类返回 {@code null}。
     *
     * <p>以不带命名空间的 path 存在 id 字段里：要素不是注册表条目，裸标签是神秘模组给它的唯一名字。</p>
     */
    public String essentiaTag() {
        return this.kind == GPRecipeStackKind.ESSENTIA ? this.id.getPath() : null;
    }

    /** 由神秘要素标签构造一个要素条目。 */
    public static GPRecipeStack essentia(String tag, int amount) {
        return new GPRecipeStack(GPRecipeStackKind.ESSENTIA,
                ResourceLocation.fromNamespaceAndPath("thaumcraft", tag),
                amount, null);
    }

    /**
     * 记住物品栈数据组件的物品条目。
     *
     * <p>凡是在描述一份真实栈而不是索取它时都需要：端口窗口列出它装了什么，磨损的零件不能被列成
     * 全新的。自身没有组件的栈不携带 tag，普通物品因此与以前完全一样往返。</p>
     */
    public static GPRecipeStack item(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        CompoundTag components = componentsOf(stack);
        return new GPRecipeStack(GPRecipeStackKind.ITEM, id, stack.getCount(), components);
    }

    /** 仅按物品 id 匹配、忽略数据组件的条目；用于燃料这类按物品种类判定的输入。 */
    public static GPRecipeStack anyComponentsItem(ResourceLocation id, long amount) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG_ANY_COMPONENTS, true);
        return new GPRecipeStack(GPRecipeStackKind.ITEM, id, amount, tag);
    }

    /**
     * 物品栈的组件，编码成 tag；没有组件时返回 {@code null}。
     *
     * <p>经 {@code DataComponents.CODEC} 编码而不是手工拷贝，整个组件表因此都能传递，包括这个类
     * 从未听说过的模组组件。</p>
     */
    @Nullable
    private static CompoundTag componentsOf(ItemStack stack) {
        if (stack.isEmpty() || stack.getComponentsPatch().isEmpty()) {
            return null;
        }
        DataResult<Tag> encoded = DataComponentPatch.CODEC.encodeStart(
                NbtOps.INSTANCE, stack.getComponentsPatch());
        Tag tag = encoded.result().orElse(null);
        if (!(tag instanceof CompoundTag compound)) {
            return null;
        }
        CompoundTag wrapper = new CompoundTag();
        wrapper.put(TAG_COMPONENTS, compound);
        return wrapper;
    }

    /** 该栈点名的流体；属于其他种类或 id 未知时返回 {@code null}。 */
    public Fluid fluid() {
        if (this.kind != GPRecipeStackKind.FLUID) {
            return null;
        }
        return BuiltInRegistries.FLUID.getOptional(this.id).orElse(null);
    }

    /** 展开成物品栈；其他种类返回 {@code ItemStack.EMPTY}。 */
    public ItemStack toItemStack() {
        Item item = item();
        if (item == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item, (int) Math.min(Integer.MAX_VALUE, this.amount));
        applyComponents(stack);
        return stack;
    }

    /**
     * 把条目记录的组件放回新建的栈上。
     *
     * <p>除非条目由 {@link #item(ItemStack)} 构造或在配方里写明了组件，否则是空操作：
     * {@code any_components} 标记不是一组组件，会被跳过。</p>
     */
    private void applyComponents(ItemStack stack) {
        CompoundTag wrapper = this.tag;
        if (wrapper == null) {
            return;
        }
        Tag recorded = wrapper.get(TAG_COMPONENTS);
        if (!(recorded instanceof CompoundTag compound)) {
            return;
        }
        DataResult<DataComponentPatch> parsed = DataComponentPatch.CODEC.parse(
                NbtOps.INSTANCE, compound);
        parsed.result().ifPresent(stack::applyComponents);
    }

    /** 展开成流体栈；其他种类返回 {@code FluidStack.EMPTY}。 */
    public FluidStack toFluidStack() {
        Fluid fluid = fluid();
        if (fluid == null) {
            return FluidStack.EMPTY;
        }
        return new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, this.amount));
    }
}
