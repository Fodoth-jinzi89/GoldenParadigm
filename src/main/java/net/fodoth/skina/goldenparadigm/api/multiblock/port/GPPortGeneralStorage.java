package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;

/**
 * 通用总成背后的存储：一个部件里同时容纳所有种类。
 *
 * <p>其他端口各自只装一个种类，也只被问及那一个种类。这个总成按全类型存储元件的方式，同时持有全部
 * 五种的一小片，于是一个部件就能同时供给需要物品、流体和能量的机器。</p>
 *
 * <h2>两个数值</h2>
 *
 * <pre>
 * bytes = 1024 * 4^(level-1)
 * types =    4 * level
 * </pre>
 *
 * <p>字节按等比增长，种类按线性增长，AE 的元件也是这么定的：容量是等级买来的东西，种类数则是
 * “它是一个元件”这件事本身的属性。由此带来的结果是，每个种类分到的字节量会随等级<em>增长</em>——
 * ULV 是 256，MAX 是 45.8 G——而不是保持不变。</p>
 *
 * <h2>为什么每个种类都有自己的格子</h2>
 *
 * <p>元件预算被分成四份——能量有自己的存储和自己的数值，因此不占格子——并且<b>每个种类至少分到一个</b>。
 * AE 的共享池是另一种做法，也是元件本身的做法，但机器一次只问一个种类：某个恰好排在物品库存之后
 * 到达的合成会发现它那份流体已经被吃掉，而窗口无从解释原因。固定的划分能让每个种类都始终可达，
 * 而这正是把它们放进同一个部件的意义。</p>
 *
 * <p>一个字节等于任意内容的一个单位——一个物品、一 mB 流体、一个 Mekanism 单位、一点源质——
 * 能量除外：能量按一千比一折算成字节，好让它的数字与其他种类并排，而不是把它们压成小数。</p>
 */
public class GPPortGeneralStorage {

    private final int typeBudget;
    /** 单个格子的容量，以字节计：该等级的预算分摊到各格。 */
    private final int cellBytes;
    /** 格子总数，为四种以字节计的种类之和。 */
    private final int totalCells;

    /** 等级，保留下来供开关读取的按种类配额使用。 */
    private final GPPortTier tier;
    /** 玩家的布局开关，每次写入时询问，而不是在构造时固化。 */
    private final BooleanSupplier split;
    private final Runnable changedHook;

    private final ItemStackHandler items;
    private final GPPortFluidStorage fluids;
    private final GPPortEnergyStorage energy;
    private final Object chemicals;
    private final Object essentia;

    public GPPortGeneralStorage(GPPortTier tier, BooleanSupplier singleCell,
                              BooleanSupplier active,
                              BooleanSupplier output,
                              Runnable changedHook) {
        this.typeBudget = tier.generalTypes();
        this.tier = tier;
        this.split = singleCell;
        this.changedHook = changedHook;

        // 每个存储都按整个布局的大小构建，且永不重建：开关只决定每个种类能用多少，
        // 而各存储在每次写入时都会询问它。
        //
        // 这不只是更整洁——重建会交出新的存储对象，而方块之外的一切都还握着旧的。
        // 某个缓存了 handler 的样板供应器会继续往一个被遗弃的缓冲区里写，这就是为什么
        // 切换开关看起来像是吞掉了内容：它们去了没人读取的地方。
        int cells = tier.generalTotalCells();
        this.totalCells = cells;
        this.cellBytes = tier.generalCellBytes();

        int limit = this.cellBytes;
        this.items = new ItemStackHandler(cells) {
            @Override
            public int getSlotLimit(int slot) {
                return limit;
            }

            @Override
            protected int getStackLimit(int slot, @NotNull ItemStack stack) {
                // 用格子自身的上限，而不是物品自己的堆叠上限：格子是一个缓冲，
                // 原版的不可堆叠规则属于物品栏规则，不适用于它。
                return limit;
            }

            /**
             * 在入口处执行分格规则。
             *
             * <p>分格模式把一种物品限制在本种类分到的格子里，于是同时到达的四个种类无法互相挤出去。
             * 整格模式让一种物品使用全部格子，这正是由单一散装来源供料的产线想要的。</p>
             */
            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (!stack.isEmpty()) {
                    int quota = quota(0);
                    if (slot >= quota) {
                        return stack;
                    }
                    if (splitMode() && holdsElsewhereBeneath(slot, stack, quota)) {
                        return stack;
                    }
                    // 最后才裁剪，此时布局已经决定该格子可以装这个种类：字节预算是部件自身的上限，
                    // 而整格模式允许一个种类一直用到它。
                    long room = roomFor(GPPortGeneralStorageKind.ITEM, stack.getCount());
                    if (room <= 0) {
                        return stack;
                    }
                    int offeredCount = (int) Math.min(stack.getCount(), room);
                    ItemStack offered = stack.copyWithCount(offeredCount);
                    ItemStack leftover = super.insertItem(slot, offered, simulate);
                    int accepted = offeredCount - leftover.getCount();
                    int remaining = stack.getCount() - accepted;
                    return remaining <= 0 ? ItemStack.EMPTY : stack.copyWithCount(remaining);
                }
                return super.insertItem(slot, stack, simulate);
            }

            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (amount <= 0) {
                    return ItemStack.EMPTY;
                }
                validateSlotIndex(slot);
                ItemStack existing = this.stacks.get(slot);
                if (existing.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                int taken = Math.min(amount, existing.getCount());
                if (!simulate) {
                    this.stacks.set(slot,
                            taken == existing.getCount() ? ItemStack.EMPTY
                                    : existing.copyWithCount(existing.getCount() - taken));
                    onContentsChanged(slot);
                }
                return existing.copyWithCount(taken);
            }

            /**
             * 配额之下的某个格子里是否已经装着这种物品。
             *
             * <p>只统计本种类可以使用的格子：先前整格模式遗留在配额之上的堆叠，并不在争同一份空间。</p>
             */
            private boolean holdsElsewhereBeneath(int slot, ItemStack stack, int quota) {
                for (int index = 0; index < Math.min(quota, getSlots()); index++) {
                    if (index == slot) {
                        continue;
                    }
                    ItemStack other = getStackInSlot(index);
                    if (!other.isEmpty() && ItemStack.isSameItemSameComponents(other, stack)) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            protected void onContentsChanged(int slot) {
                GPPortGeneralStorage.this.changedHook.run();
            }
        };

        this.fluids = new GPPortFluidStorage(cells, this.cellBytes, this::spreadEverywhere);
        this.fluids.setChangedHook(changedHook);
        this.fluids.setQuota(() -> quota(1));
        this.fluids.setRoom(wanted -> (int) this.roomFor(GPPortGeneralStorageKind.FLUID, wanted));

        // 能量不按字节预算确定大小：它必须给出与本等级专用能量端口相同的容量和速率，
        // 否则机器统计双舱室时会从总成读到一个与旁边舱室不同的数字。模式决定用表中的哪一半，
        // 与舱室或发电机完全一致。
        boolean isOutput = output.getAsBoolean();
        this.energy = new GPPortEnergyStorage(
                isOutput ? tier.energyOutputCapacityExact()
                        : tier.energyCapacityExact(),
                isOutput ? tier.energyOutputTransferExact()
                        : tier.energyTransferExact());
        this.energy.setChangedHook(changedHook);

        this.chemicals = GPPortStorages.createChemical(cells, this.cellBytes,
                this::spreadEverywhere, changedHook);
        GPPortStorages.setChemicalQuota(this.chemicals, () -> quota(2));
        GPPortStorages.setChemicalRoom(this.chemicals, wanted -> this.roomFor(GPPortGeneralStorageKind.CHEMICAL, wanted));

        this.essentia = GPPortStorages.createEssentia(cells, this.cellBytes,
                this::spreadEverywhere, active, output, changedHook);
        GPPortStorages.setEssentiaQuota(this.essentia, () -> quota(3));
        GPPortStorages.setEssentiaRoom(this.essentia, wanted -> (int) this.roomFor(GPPortGeneralStorageKind.ESSENTIA, wanted));
    }

    /**
     * 内部各存储自己的堆叠开关，始终关闭。
     *
     * <p>它们的开关问的是“一个条目能否占用多个格子”，这与总成的“四个种类是否共用格子”是不同的问题。
     * 共用与否由下面的配额决定，所以这些存储被告知可以自由铺开，然后由配额把它们限制在各自份额内。</p>
     */
    private boolean spreadEverywhere() {
        return false;
    }

    // ---- 写入配额 ----
    //
    // 所有存储都是整个布局的大小。开关决定的是每个种类可以填满其中多少格子，而且是写入时询问、
    // 而非构造时固定：固定大小要改动就得重建，而重建正是丢内容的原因。

    /** 各格子是否在种类之间共用，而不是每个种类都允许占用全部。 */
    private boolean splitMode() {
        return this.split.getAsBoolean();
    }

    /** 当前布局下某个种类可以填满的格子数。 */
    private int quota(int kindIndex) {
        return splitMode() ? this.tier.generalCellsForKind(kindIndex) : this.totalCells;
    }

    /**
     * 该种类还能取走多少 {@code wanted}，以字节计。
     *
     * <p>部件只维护一份预算，开关决定它如何分配。分格模式给每个种类各自一份份额，并在那里截住它。
     * 整格模式允许一个种类借用他人的份额——但最多也只是部件剩下的量，因此没有哪个种类能把总量
     * 推过预算。这就是开关的意义所在：不是让部件变大，只是换一种方式填满它。</p>
     */
    private long roomFor(GPPortGeneralStorageKind kind, long wanted) {
        if (wanted <= 0) {
            return 0L;
        }
        if (splitMode()) {
            long share = (long) this.cellBytes * this.tier.generalCellsForKind(kind.ordinal());
            return Math.max(0L, Math.min(wanted, share - used(kind)));
        }
        return Math.max(0L, Math.min(wanted, byteBudget() - used()));
    }

    /** 某个种类已占用的字节数。 */
    private long used(GPPortGeneralStorageKind kind) {
        return switch (kind) {
            case ITEM -> itemBytes();
            case FLUID -> this.fluids.totalAmount();
            case CHEMICAL -> sum(GPPortStorages.chemicalContents(this.chemicals));
            case ESSENTIA -> sum(GPPortStorages.essentiaContents(this.essentia));
        };
    }

    /** 四个种类合计已占用的字节数。 */
    private long used() {
        return itemBytes() + this.fluids.totalAmount()
                + sum(GPPortStorages.chemicalContents(this.chemicals))
                + sum(GPPortStorages.essentiaContents(this.essentia));
    }

    private long itemBytes() {
        long total = 0L;
        for (int slot = 0; slot < this.items.getSlots(); slot++) {
            ItemStack stack = this.items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static long sum(List<GPRecipeStack> stacks) {
        long total = 0L;
        for (GPRecipeStack stack : stacks) {
            total += stack.amount();
        }
        return total;
    }

    // ---- 五个存储，供实体自身的字段使用 ----

    public ItemStackHandler items() {
        return this.items;
    }

    public GPPortFluidStorage fluids() {
        return this.fluids;
    }

    public GPPortEnergyStorage energy() {
        return this.energy;
    }

    public Object chemicals() {
        return this.chemicals;
    }

    public Object essentia() {
        return this.essentia;
    }

    /** 该总成持有的化学品，供窗口与 Jade 面板使用。 */
    public List<GPRecipeStack> chemicalContents() {
        return GPPortStorages.chemicalContents(this.chemicals);
    }

    /** 该总成持有的要素，供窗口与 Jade 面板使用。 */
    public List<GPRecipeStack> essentiaContents() {
        return GPPortStorages.essentiaContents(this.essentia);
    }

    // ---- 窗口显示的两个数值 ----

    /**
     * 总成能容纳的字节数，它不随布局改变。
     *
     * <p>开关决定的是这份预算<em>如何分配</em>，而不是它有多大：分格模式把它在四个种类之间分开，
     * 整格模式让一个种类全部花掉。玩家取消分摊并不会让部件变得四倍宽敞。</p>
     */
    public long byteBudget() {
        return (long) this.cellBytes * this.totalCells;
    }

    /** 总成总共能容纳的种类数。 */
    public int typeBudget() {
        return this.typeBudget;
    }

    /** 格子总数，为四种以字节计的种类之和。 */
    public int totalCells() {
        return this.totalCells;
    }

    /** 单个格子能装多少，以字节计：衡量条目跨格数的正是这个数字。 */
    public int cellBytes() {
        return this.cellBytes;
    }

    /**
     * 当前已用的字节数，为四种以字节计的种类之和。
     *
     * <p>每次重新累加而不是追踪增量：增量计数器必须在每一条移动内容的路径上调整，漏掉一处就会
     * 永久错误且无从察觉。把实际存在的东西加起来不会漂移。</p>
     *
     * <p>能量不计入。它的存储按能量表确定大小，而不是按这份预算，所以把电量算进字节会让部件显示得
     * 比实际更满——何况储存在舱室里的电量并不是合成会与物品争夺的东西。</p>
     */
    public long bytesUsed() {
        return used();
    }

    /**
     * 当前已用的种类数：每种不同的持有物计一次，能量不计入。
     *
     * <p>同种物品的两个槽位只计一次——种类指一种东西，而不是一个格子。</p>
     */
    public int typesUsed() {
        Set<String> seen = new HashSet<>();

        for (int slot = 0; slot < this.items.getSlots(); slot++) {
            ItemStack stack = this.items.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                seen.add("item:" + BuiltInRegistries.ITEM.getKey(stack.getItem()));
            }
        }
        for (int tank = 0; tank < this.fluids.getTanks(); tank++) {
            var stack = this.fluids.getFluidInTank(tank);
            if (!stack.isEmpty()) {
                seen.add("fluid:" + BuiltInRegistries.FLUID.getKey(stack.getFluid()));
            }
        }
        for (GPRecipeStack stack : GPPortStorages.chemicalContents(this.chemicals)) {
            seen.add("chemical:" + stack.id());
        }
        for (GPRecipeStack stack : GPPortStorages.essentiaContents(this.essentia)) {
            seen.add("essentia:" + stack.id());
        }

        return seen.size();
    }

    // ---- 持久化 ----
    //
    // 一个标签装下全部五个存储，按种类分键。实体自己的保存路径按端口所属种类挑一个存储；
    // 总成同时是五个种类，所以它自己写。

    private static final String TAG_ITEMS = "Items";
    private static final String TAG_FLUIDS = "Fluids";
    private static final String TAG_ENERGY = "Energy";
    private static final String TAG_CHEMICALS = "Chemicals";
    private static final String TAG_ESSENTIA = "Essentia";

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.put(TAG_ITEMS, this.items.serializeNBT(registries));
        tag.put(TAG_FLUIDS, this.fluids.save(registries));
        CompoundTag energyTag = new CompoundTag();
        this.energy.save(energyTag);
        tag.put(TAG_ENERGY, energyTag);
        tag.put(TAG_CHEMICALS, GPPortStorages.saveChemical(this.chemicals, registries));
        tag.put(TAG_ESSENTIA, GPPortStorages.saveEssentia(this.essentia, registries));
        return tag;
    }

    public void load(CompoundTag tag,
                     HolderLookup.Provider registries) {
        if (tag.contains(TAG_ITEMS)) {
            this.items.deserializeNBT(registries, tag.getCompound(TAG_ITEMS));
        }
        if (tag.contains(TAG_FLUIDS)) {
            this.fluids.load(tag.getCompound(TAG_FLUIDS), registries);
        }
        if (tag.contains(TAG_ENERGY)) {
            this.energy.load(tag.getCompound(TAG_ENERGY));
        }
        if (tag.contains(TAG_CHEMICALS)) {
            GPPortStorages.loadChemical(this.chemicals, tag.getCompound(TAG_CHEMICALS), registries);
        }
        if (tag.contains(TAG_ESSENTIA)) {
            GPPortStorages.loadEssentia(this.essentia, tag.getCompound(TAG_ESSENTIA), registries);
        }
    }
}
