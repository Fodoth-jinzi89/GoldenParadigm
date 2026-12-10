package net.fodoth.skina.goldenparadigm.impl.common.port;

import com.mojang.logging.LogUtils;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import thaumcraft.api.aspects.Aspect;
import net.minecraft.core.Direction;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.api.aspects.IAspectContainer;
import thaumcraft.api.aspects.IEssentiaTransport;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/**
 * 源质端口背后的储罐，并在入口处强制执行堆叠模式。
 *
 * <p>源质没有自己的堆叠类型：Thaumcraft 用 {@code Aspect} 加一个计数来表示它，容器则暴露
 * {@link AspectList}。这个类让每个储罐保存一个 {@code Aspect}，好让堆叠模式能以与流体、化学品
 * 相同的方式应用——一个罐只装一种要素，模式决定单一要素能否占满整个端口。</p>
 *
 * <p>放在实现包（{@code impl/common/port}）里：在端口实体无条件加载的类里点名 {@code Aspect}，会让
 * 未安装 Thaumcraft 的游戏直接崩溃。</p>
 */
public class GPPortEssentiaStorage implements IAspectContainer, IEssentiaTransport {

    private static final String TAG_TANKS = "Tanks";
    private static final String TAG_ASPECT = "Aspect";
    private static final String TAG_AMOUNT = "Amount";

    /** 本类自己的日志，不依赖模组主类：api 包不引用实现那一侧。 */
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * 端口在激活时宣告的吸引力。
     *
     * <p>是 Thaumcraft 蓄能罐那 24 的两倍。端口是一台大型机器的一个面，而不是独立的小罐，
     * 所以它必须比周围的管道吸得更强，否则源质根本不会过来；翻倍正是给它这份优先级。</p>
     */
    private static final int RESERVOIR_SUCTION = 48;

    private final Aspect[] aspects;
    private final int[] amounts;
    private final int tankCapacity;
    private final BooleanSupplier singleCell;
    /** 端口是否处于激活模式；只有那时它才宣告吸引力。 */
    private final BooleanSupplier active;
    /** 该端口是否做输出；输出会宣告同一个数值的负值。 */
    private final BooleanSupplier output;
    /** 可用的储罐数量。实时读取，因此切换开关永远不必重建这个存储。 */
    private IntSupplier quota = () -> Integer.MAX_VALUE;
    /** 一次请求实际最多能被取走多少。参见流体存储的 {@code room}。 */
    private IntUnaryOperator room = wanted -> wanted;
    private Runnable changedHook = () -> {
    };

    public GPPortEssentiaStorage(int tankCount, int tankCapacity, BooleanSupplier singleCell,
                               BooleanSupplier active, BooleanSupplier output) {
        int count = Math.max(1, tankCount);
        this.aspects = new Aspect[count];
        this.amounts = new int[count];
        this.tankCapacity = tankCapacity;
        this.singleCell = singleCell;
        this.active = active;
        this.output = output;
    }

    /**
     * 限制本存储可以使用的储罐数量。
     *
     * <p>每次写入时询问，而不是在构造时确定，这样玩家的开关无需替换存储对象就能生效——
     * 这正是让外部引用保持有效的原因。</p>
     */
    public void setQuota(IntSupplier quota) {
        this.quota = quota;
    }

    /** 限制本存储一次请求最多能取走多少，供共享预算的端口使用。 */
    public void setRoom(IntUnaryOperator room) {
        this.room = room;
    }

    /** 某个储罐下标是否在配额之内。 */
    private boolean inQuota(int tank) {
        return tank < this.quota.getAsInt();
    }

    public void setChangedHook(Runnable hook) {
        this.changedHook = hook;
    }

    public int tankCount() {
        return this.aspects.length;
    }

    public int totalAmount() {
        int total = 0;
        for (int amount : this.amounts) {
            total += amount;
        }
        return total;
    }

    /** 非空的储罐，供窗口显示使用。 */
    public List<AspectList> contents() {
        List<AspectList> out = new ArrayList<>();
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] != null && this.amounts[index] > 0) {
                AspectList single = new AspectList();
                single.add(this.aspects[index], this.amounts[index]);
                out.add(single);
            }
        }
        return out;
    }

    /**
     * 这个罐的内容，作为端口窗口可以列出的行。
     *
     * <p>源质没有注册表条目，因此每一行带上要素的 tag 以及本模组为它使用的堆叠类型。</p>
     */
    public List<GPRecipeStack> windowContents() {
        List<GPRecipeStack> rows = new ArrayList<>();
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] == null || this.amounts[index] <= 0) {
                continue;
            }
            rows.add(GPRecipeStack.essentia(this.aspects[index].getTag(), this.amounts[index]));
        }
        return rows;
    }

    /** 已经在装这种要素的储罐，没有则为 {@code null}。 */
    @Nullable
    private Integer tankOf(Aspect aspect) {
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] == aspect) {
                return index;
            }
        }
        return null;
    }

    /**
     * 某个游戏 id 所指的要素，Thaumcraft 没有这种要素时为 {@code null}。
     *
     * <p>要素不是注册表条目：它们是以 tag 为键的静态表，所以像 {@code thaumcraft:aer} 这样的 id
     * 是按路径解析的。</p>
     */
    @Nullable
    private static Aspect aspectOf(ResourceLocation id) {
        return Aspect.getAspect(id.getPath());
    }

    /** 本端口持有多少某种要素。 */
    public long amountOf(ResourceLocation id) {
        Aspect aspect = aspectOf(id);
        Integer tank = aspect == null ? null : tankOf(aspect);
        return tank == null ? 0L : this.amounts[tank];
    }

    /**
     * 当前持有的要素，以游戏 id 表示。
     *
     * <p>是 {@link #aspectOf} 的逆过程：{@code Aspect} 没有注册表条目，所以 id 由要素的 tag 在
     * {@code thaumcraft} 命名空间下重建。供激活的端口在向邻居推送时遍历自身内容使用。</p>
     */
    public List<ResourceLocation> aspectIds() {
        List<ResourceLocation> ids = new ArrayList<>();
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] != null && this.amounts[index] > 0) {
                ids.add(ResourceLocation.fromNamespaceAndPath("thaumcraft", this.aspects[index].getTag()));
            }
        }
        return ids;
    }

    /**
     * 取走至多 {@code amount} 的某种要素。
     *
     * @return 实际取走的量
     */
    public long takeById(ResourceLocation id, long amount) {
        Aspect aspect = aspectOf(id);
        if (aspect == null || amount <= 0) {
            return 0L;
        }
        int wanted = (int) Math.min(amount, Integer.MAX_VALUE);
        return take(aspect, wanted);
    }

    /**
     * 加入至多 {@code amount} 的某种要素。
     *
     * @return 实际接受的量
     */
    public long addById(ResourceLocation id, long amount) {
        Aspect aspect = aspectOf(id);
        if (aspect == null || amount <= 0) {
            return 0L;
        }
        int offered = (int) Math.min(amount, Integer.MAX_VALUE);
        return add(aspect, offered);
    }

    /**
     * 本端口还能再接受多少某种要素，上限为 {@code wanted}。
     *
     * <p>遍历储罐的方式与 {@link #add} 相同，因此预测与实际插入不可能不一致——宣称有空间的舱室
     * 必须真的能收下产物。</p>
     */
    public long roomFor(ResourceLocation id, long wanted) {
        Aspect aspect = aspectOf(id);
        if (aspect == null || wanted <= 0) {
            return 0L;
        }
        long room = 0L;
        boolean started = false;
        for (int index = 0; index < this.aspects.length && room < wanted && inQuota(index); index++) {
            boolean same = this.aspects[index] == aspect;
            boolean free = this.aspects[index] == null || this.amounts[index] <= 0;
            // 第一个罐可以装这种要素或者为空；此后只算同一个罐，
            // 因为堆叠模式决定究竟能否再开第二个罐。
            if (same) {
                room += this.tankCapacity - this.amounts[index];
                started = true;
            } else if (!started && free && !this.singleCell.getAsBoolean()) {
                room += this.tankCapacity;
                started = true;
            }
        }
        return Math.min(room, wanted);
    }

    /**
     * 这种要素可以进入的储罐，必须拒绝时为 {@code null}。
     *
     * <p>规则与流体舱室相同：已经在装这种要素的罐总能接受更多；在单格模式下只有空罐才能开始
     * 装新的东西。</p>
     */
    @Nullable
    private Integer admit(Aspect aspect) {
        Integer existing = tankOf(aspect);
        if (existing != null) {
            return existing;
        }
        if (!this.singleCell.getAsBoolean()) {
            for (int index = 0; index < this.aspects.length; index++) {
                if (inQuota(index) && this.amounts[index] < this.tankCapacity) {
                    return index;
                }
            }
            return null;
        }
        for (int index = 0; index < this.aspects.length; index++) {
            if (inQuota(index) && (this.aspects[index] == null || this.amounts[index] <= 0)) {
                return index;
            }
        }
        return null;
    }

    /**
     * 接受至多 {@code amount} 的某种要素，返回实际收下的量。
     *
     * <p>整端口的入口：堆叠模式在这里生效，因此管道询问空间时得到的答案与机器自身投料的路径
     * 完全一致。</p>
     */
    public int add(Aspect aspect, int amount) {
        if (aspect == null || amount <= 0) {
            return 0;
        }
        // 先裁剪，这样借用他人份额的种类无法越过部件的总量。
        int allowed = this.room.applyAsInt(amount);
        if (allowed <= 0) {
            return 0;
        }
        if (!this.singleCell.getAsBoolean()) {
            int accepted = 0;
            int remaining = allowed;
            for (int index = 0; index < this.aspects.length && remaining > 0 && inQuota(index); index++) {
                int moved = addTo(index, aspect, remaining);
                accepted += moved;
                remaining -= moved;
            }
            return accepted;
        }
        Integer tank = admit(aspect);
        return tank == null ? 0 : addTo(tank, aspect, allowed);
    }

    private int addTo(int tank, Aspect aspect, int amount) {
        if (this.aspects[tank] != aspect) {
            if (this.aspects[tank] != null && this.amounts[tank] > 0) {
                return 0;
            }
            this.aspects[tank] = aspect;
            this.amounts[tank] = 0;
        }
        int room = this.tankCapacity - this.amounts[tank];
        int moved = Math.min(room, amount);
        if (moved > 0) {
            this.amounts[tank] += moved;
            this.changedHook.run();
        }
        return moved;
    }

    /** 取走至多 {@code amount} 的某种要素，返回实际取走的量。 */
    public int take(Aspect aspect, int amount) {
        if (aspect == null || amount <= 0) {
            return 0;
        }
        int taken = 0;
        int remaining = amount;
        for (int index = 0; index < this.aspects.length && remaining > 0; index++) {
            if (this.aspects[index] != aspect) {
                continue;
            }
            int moved = Math.min(this.amounts[index], remaining);
            this.amounts[index] -= moved;
            taken += moved;
            remaining -= moved;
            if (this.amounts[index] <= 0) {
                this.aspects[index] = null;
            }
        }
        if (taken > 0) {
            this.changedHook.run();
        }
        return taken;
    }

    // ---- IAspectContainer：管道看到的部分 ----

    @Override
    public AspectList getAspects() {
        AspectList list = new AspectList();
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] != null && this.amounts[index] > 0) {
                list.add(this.aspects[index], this.amounts[index]);
            }
        }
        return list;
    }

    @Override
    public void setAspects(AspectList list) {
        for (int index = 0; index < this.aspects.length; index++) {
            this.aspects[index] = null;
            this.amounts[index] = 0;
        }
        if (list != null) {
            for (Aspect aspect : list.getAspects()) {
                if (aspect != null) {
                    add(aspect, list.getAmount(aspect));
                }
            }
        }
        this.changedHook.run();
    }

    @Override
    public boolean doesContainerAccept(Aspect aspect) {
        return admit(aspect) != null;
    }

    @Override
    public int addToContainer(Aspect aspect, int amount) {
        return amount - add(aspect, amount);
    }

    @Override
    public boolean takeFromContainer(Aspect aspect, int amount) {
        return take(aspect, amount) >= amount;
    }

    @Override
    public boolean doesContainerContainAmount(Aspect aspect, int amount) {
        return containerContains(aspect) >= amount;
    }

    @Override
    public int containerContains(Aspect aspect) {
        int total = 0;
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] == aspect) {
                total += this.amounts[index];
            }
        }
        return total;
    }

    // ---- IEssentiaTransport：管道够得着的部分 ----

    @Override
    public boolean isConnectable(Direction side) {
        return true;
    }

    /**
     * 是否允许源质从这个面进入。
     *
     * <p>两个方向都是开放的。端口自身的输入/输出开关已经决定它属于机器的哪一半；这里再拒绝一次，
     * 会让一个朝向正确的储罐悄悄拒绝自己的供给。</p>
     */
    @Override
    public boolean canInputFrom(Direction side) {
        return true;
    }

    @Override
    public boolean canOutputTo(Direction side) {
        return true;
    }

    /** 吸引力由模式算出，因此外部的写入无事可做。 */
    @Override
    public void setSuction(Aspect aspect, int amount) {
    }

    /**
     * 本端口索取的要素，它不在索取时为 {@code null}。
     *
     * <p>输入端口会报出自己已持有的要素，好让管道知道该送什么；被动端口与输出端口都回答
     * {@code null}，因为两者都不是汇聚端。</p>
     */
    @Override
    public Aspect getSuctionType(Direction side) {
        if (this.output.getAsBoolean() || suctionAmount() == 0) {
            return null;
        }
        return getEssentiaType(side);
    }

    /**
     * 本端口吸得有多强，以管道比较所用的单位计。
     *
     * <p>被动时为 0：端口是机器投料的缓冲，宣告吸引力会让它去和管道争抢自己并不想要的源质。
     * 一旦激活，它就与蓄能罐相当——不过输出模式下符号相反，因为此时端口是源而不是汇聚端。</p>
     */
    @Override
    public int getSuctionAmount(Direction side) {
        return suctionAmount();
    }

    private int suctionAmount() {
        if (!this.active.getAsBoolean()) {
            return 0;
        }
        // 满的输入口没有空间，于是不再索取——蓄能罐用的也是这条规则。
        if (!this.output.getAsBoolean() && totalAmount() >= totalCapacity()) {
            return 0;
        }
        return this.output.getAsBoolean() ? -RESERVOIR_SUCTION : RESERVOIR_SUCTION;
    }

    /** 所有储罐的合计空间。 */
    private int totalCapacity() {
        return this.aspects.length * this.tankCapacity;
    }

    @Override
    public int takeEssentia(Aspect aspect, int amount, Direction side) {
        return take(aspect, amount);
    }

    @Override
    public int addEssentia(Aspect aspect, int amount, Direction side) {
        return add(aspect, amount);
    }

    /**
     * 探测版写入：存储总线与样板供应器先用它问「能收多少」。
     *
     * <p><b>这个覆写是必需的。</b>{@code IEssentiaTransport} 给的默认实现是
     * {@code return 0}（就两条字节码：{@code iconst_0 / ireturn}），而
     * {@code EssentiaContainerStorage.insert} 在 {@code SIMULATE} 阶段只信这个返回值：
     * 拿到 0 就判定「目标收不了」，于是根本不发起真正的写入。</p>
     *
     * <p>表现就是：ME 存储总线贴着端口时，要素停在网络里或样板供应器里不动；
     * 而在网络里塞一个能存要素的元件，要素改从网络内部消化，看起来就"正常"了 ——
     * 那只是绕开了这条判定，不是修好了它。</p>
     */
    @Override
    public int simulateAddEssentia(Aspect aspect, int amount, Direction side) {
        if (aspect == null || amount <= 0) {
            return 0;
        }
        Integer tank = admit(aspect);
        if (tank == null) {
            return 0;
        }
        int room = Math.max(0, Math.min(amount, this.tankCapacity - this.amounts[tank]));
        if (room > 0 && !this.simulateLogged) {
            this.simulateLogged = true;
            LOGGER.info(
                    "[GT] simulateAddEssentia({}) accepted probe: room {} of {}",
                    aspect.getTag(), room, amount);
        }
        return room;
    }

    /**
     * 探测版抽取，与 {@link #simulateAddEssentia} 对称。
     *
     * <p>默认实现同样是 {@code return 0}，不覆写的话任何经 {@code IEssentiaTransport}
     * 从端口抽要素的装置（存储总线、导出总线）都会认为端口是空的。</p>
     */
    @Override
    public int simulateTakeEssentia(Aspect aspect, int amount, Direction side) {
        if (aspect == null || amount <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(amount, containerContains(aspect)));
    }

    /** 只打印一次，避免每 tick 刷屏。 */
    private boolean simulateLogged;

    /** 本端口持有的第一个要素，管道在决定抽取之前问的正是这个。 */
    @Override
    public Aspect getEssentiaType(Direction side) {
        for (Aspect aspect : this.aspects) {
            if (aspect != null) {
                return aspect;
            }
        }
        return null;
    }

    @Override
    public int getEssentiaAmount(Direction side) {
        return totalAmount();
    }

    /**
     * 管道要连上它必须超过的下限。
     *
     * <p>只在激活时报出，理由与面上的数值相同：被动的端口完全不参与吸引力竞争。</p>
     */
    @Override
    public int getMinimumSuction() {
        if (!this.active.getAsBoolean()) {
            return 0;
        }
        return this.output.getAsBoolean() ? -RESERVOIR_SUCTION : RESERVOIR_SUCTION;
    }

    // ---- 持久化 ----

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (int index = 0; index < this.aspects.length; index++) {
            if (this.aspects[index] == null || this.amounts[index] <= 0) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            // 要素自己的 tag 就是它的身份；背后没有注册表 id。
            entry.putString(TAG_ASPECT, this.aspects[index].getTag());
            entry.putInt(TAG_AMOUNT, this.amounts[index]);
            list.add(entry);
        }
        tag.put(TAG_TANKS, list);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        for (int index = 0; index < this.aspects.length; index++) {
            this.aspects[index] = null;
            this.amounts[index] = 0;
        }
        ListTag list = tag.getList(TAG_TANKS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size() && index < this.aspects.length; index++) {
            CompoundTag entry = list.getCompound(index);
            Aspect aspect = Aspect.getAspect(entry.getString(TAG_ASPECT));
            if (aspect == null) {
                continue;
            }
            this.aspects[index] = aspect;
            // 截断而不信任，方式与流体舱室对缩小的储罐所做的相同。
            this.amounts[index] = Math.min(entry.getInt(TAG_AMOUNT), this.tankCapacity);
        }
    }
}
