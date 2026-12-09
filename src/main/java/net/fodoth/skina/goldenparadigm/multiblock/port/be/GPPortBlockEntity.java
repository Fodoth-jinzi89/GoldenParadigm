package net.fodoth.skina.goldenparadigm.multiblock.port.be;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;


import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortEnergyTiers;
import net.fodoth.skina.goldenparadigm.multiblock.port.block.GPPortBlock;
import net.fodoth.skina.goldenparadigm.multiblock.port.inventory.GPPortMenu;
import net.fodoth.skina.goldenparadigm.multiblock.port.core.GPPortEnergyStorage;
import net.fodoth.skina.goldenparadigm.multiblock.port.core.GPPortFluidStorage;
import net.fodoth.skina.goldenparadigm.multiblock.port.core.GPPortGeneralStorage;
import net.fodoth.skina.goldenparadigm.multiblock.port.core.GPPortStorages;
import net.fodoth.skina.goldenparadigm.multiblock.port.core.GPPortChannels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.world.Container;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPort;
import java.util.Locale;

/**
 * 本模组自有某个端口背后的存储。
 *
 * <p>一个方块实体类型服务所有端口；种类来自方块，等级来自方块状态。容量取自 GT 原实现的分等级表，
 * 因此一个端口装的东西与同等级的 GT 原实现端口完全一致——多方块匹配器在统计端口能提供多少时，
 * 正是与那些数字比较。</p>
 *
 * <p>等级变化时会重建 handler。重建而不是保留固定大小的缓冲，意味着端口永远不必在同一 tick 内把内容
 * 迁移到尺寸不同的存储里；内容会被重新插入新的 handler，多出的部分被丢弃，而这只会发生在玩家把一个
 * 装满了的端口改小的时候。</p>
 */
public class GPPortBlockEntity extends BlockEntity
        implements MenuProvider, Nameable, Container,
        MultiblockPort {

    private static final String TAG_CONTENT = "Content";
    private static final String TAG_MODE = "Mode";
    private static final String TAG_CHANNEL = "Channel";

    private static final String TAG_PRIORITY = "Priority";
    private static final String TAG_ENABLED = "Enabled";
    /** 堆叠模式：每个条目一格，或按需占多格。 */
    private static final String TAG_SINGLE_CELL = "SingleCell";
    /** 端口是否还会从它正对的方块拉取 / 向它推送。 */
    private static final String TAG_ACTIVE = "Active";
    /** 总成在其频道中是否算作能量输入舱室。 */
    private static final String TAG_ENERGY_CHANNEL = "EnergyChannel";
    private static final String TAG_CUSTOM_NAME = "CustomName";
    private static final String TAG_TOOL = "Tool";
    private static final String TAG_FILTER = "Filter";

    /** 三个自由输入框接受的最长文本，以字符计。 */
    public static final int TEXT_LIMIT = 64;

    @Nullable
    private IItemHandler items;
    @Nullable
    private IFluidHandler fluids;
    @Nullable
    private IEnergyStorage energy;

    /*
      左上角显示的三个自由输入框。

      <p>以普通字符串保存，默认值为面板显示的 {@code "0"}。它们按方块保存，并随方块一起消失：
      打掉的端口只掉出一个不带数据的物品，因此字段值永远不会比持有它的方块活得更久。</p>
     */
    /**
     * 玩家给这个端口起的名字，用默认名称时为 {@code null}。
     *
     * <p>以组件而不是普通字符串保存，这样它能保留样式，也能把同一个值直接写到掉落物品的
     * {@code CUSTOM_NAME} 上。</p>
     */
    @Nullable
    private Component customName;

    private String mode = DEFAULT_TEXT;
    private String channel = DEFAULT_TEXT;
    private String priority = DEFAULT_TEXT;

    /**
     * 这个端口是否参与机器。
     *
     * <p>被停用的端口依然存在、依然显示内容，但不再报告能力，因此机器既不会从它取用，也不会向它投料。
     * 窗口上的运行按钮切换的正是这一项。</p>
     */
    private boolean enabled = true;

    /**
     * 每种内容是否被限制在端口属于自己的那一份空间里。
     *
     * <p>两个方向想要的默认值相反，因为它们解决的是相反的问题。</p>
     *
     * <p><b>输入</b>端口由管道供料，而管道可能以不同速率送来好几样东西。它必须为每一样都留出空间，
     * 否则快的那种会占满整个端口，慢的那种永远进不来——所以输入默认处于单格模式，每种一份。</p>
     *
     * <p><b>输出</b>端口接收完成合成产出的东西，通常一次一种，并且希望它有尽可能大的缓冲——
     * 所以输出默认处于多格模式。</p>
     */
    private boolean singleCell;

    /**
     * 这个端口是否穿透自己的正面，而不是等着被访问。
     *
     * <p>被动是原本的行为：端口提供能力，机器或管道过来取。激活则每 tick 多走一步——输入从它正对的
     * 方块拉取，输出向它推送。这正是让舱室不必借助管道也能贴着箱子或储罐工作的原因。</p>
     *
     * <p>默认值跟随方向，因为两者想要的东西相反：输入通常由传送带或管道送入，而输出则应当把产物
     * 交出去。只有首次构建会套用默认值；之后的等级变化保留玩家的选择。</p>
     */
    private boolean active;

    /**
     * 距离下一次穿透步骤还剩多少 tick。
     *
     * <p>按等级而非每 tick 一次：便宜的端口最好也就是一秒搬一个物品。做成字段是为了让慢端口仍以
     * 稳定的节奏触发，而不是碰巧被 tick 到时才算。</p>
     */
    private int reachCountdown = 1;

    /**
     * 频道字段是否因为机器正在跑合成而被冻结。
     *
     * <p>由机器在开始反应时置位、结束时清除。频道决定一次合成从哪些端口取料、向哪些端口投料，
     * 若允许玩家在运行途中重新编组端口，会把一份进行中的配方挪到另一条产线上。</p>
     */
    private boolean channelLocked;

    /**
     * 漏斗用的化学品存储，其他种类为 {@code null}。
     *
     * <p>刻意以 {@code Object} 声明类型：具体类点名了 {@code ChemicalStack}，那种类型的字段就会在这个
     * 实体加载时被解析——而它在每个世界都会加载，包括没有 Mekanism 的世界。在确认该 mod 存在之后，
     * 由 {@link GPPortStorages} 把它收窄回来。</p>
     */
    @Nullable
    private Object chemicals;

    /** 储罐用的源质存储，其他种类为 {@code null}。理由相同。 */
    @Nullable
    private Object essentia;

    /**
     * 总成自己的存储，五个单种类端口为 {@code null}。
     *
     * <p>它是与上面五个字段并存，而不是取代它们：总成通过那些字段把自己的各个存储交出去，好让所有
     * 现有代码路径继续工作，而这个引用才是回答窗口那两个数值的地方。</p>
     */
    @Nullable
    private GPPortGeneralStorage general;

    /** 右下角的工具槽与过滤槽，各一个物品。 */
    private final ItemStackHandler toolSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            GPPortBlockEntity.this.onContentChanged();
        }
    };
    private final ItemStackHandler filterSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            GPPortBlockEntity.this.onContentChanged();
        }
    };

    /** 三个字段的默认文本，在输入任何内容之前由面板显示。 */
    public static final String DEFAULT_TEXT = "0";

    /** 当前 handler 构建时所用的等级，用于检测状态变化。 */
    private int builtTier = -1;

    /**
     * 通用总成在其频道中是否算作能量输入舱室。
     *
     * <p>只对总成有意义，也只有它有这个开关：专用舱室按构造就是舱室。总成不是——它装有每个种类——
     * 所以必须告诉它是否参与同级统计，而这决定了是加入一对还是独自以半速供能。默认为开，因为玩家
     * 放下的一个用来传电的部件，就是他期望能传电的。</p>
     */
    private boolean joinsEnergyChannel = true;

    public GPPortBlockEntity(BlockPos pos, BlockState state) {
        this(Objects.requireNonNull(GPBlockEntities.PORT).get(), pos, state);
    }

    public GPPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 这个端口携带的种类，从其方块读取。 */
    public PortKind kind() {
        return getBlockState().getBlock() instanceof GPPortBlock port ? port.kind() : PortKind.ITEM;
    }

    @Override
    public PortKind portKind() {
        return kind();
    }

    @Override
    public PortMode portMode() {
        return getBlockState().getBlock() instanceof GPPortBlock port ? port.mode() : PortMode.INPUT;
    }

    @Override
    public PortTier portTier() {
        return getBlockState().getBlock() instanceof GPPortBlock port ? port.portTier() : PortTier.ULV;
    }

    /**
     * 这个端口朝向的面。
     *
     * <p>这不是限制：端口从每一面都能访问。该设置的存在只是给激活模式一个够得着的地方——激活的端口
     * 从这个面相接的方块拉取，或向它推送。</p>
     */
    public Direction front() {
        return getBlockState().getValue(GPPortBlock.FACING);
    }


    /**
     * 把端口标记为脏，并把内容推送给附近的客户端。
     *
     * <p>窗口会列出端口持有的内容，而那张列表在两侧都从本实体构建。物品与流体端口已经没有容器槽位，
     * 所以没有任何东西会自动把内容带到客户端：没有这一步，客户端那份副本会停留在区块加载时的样子，
     * 列表会永远把端口显示成空的。</p>
     *
     * <p>能量刻意排除在外——它每 tick 从菜单的同步值读取，每 tick 广播一个数据包纯属噪声。</p>
     */
    private void onContentChanged() {
        setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state,
                    Block.UPDATE_CLIENTS);
        }
    }

    /** 同级别的 GT 原实现等级，结构扫描与之比较。 */
    public PortTier tier() {
        return portTier();
    }

    /** 如果等级与构建时不再一致，就重建 handler。 */
    private void ensureHandler() {
        int tierIndex = portTier().level();
        if (tierIndex == this.builtTier) {
            return;
        }

        boolean firstBuild = this.builtTier == -1;
        this.builtTier = tierIndex;
        if (firstBuild) {
            // 方向决定两个静止开关的默认值。只在首次构建时做：之后的构建是等级变化，
            // 玩家自己的选择必须挺过去。
            //
            // 输入默认分格，输出默认整格——单种类端口和总成都是如此。在单种类端口上，开关意味着
            // “一个条目占一格”；在总成上，它意味着“四个以字节计的种类均分格子”。无论哪种，输入都是
            // 合成取料的一方，所以它为每个种类留出空间；而输出接收完成合成产出的东西，会把整个部件
            // 让给一个种类。
            this.singleCell = mode() == PortMode.INPUT;
            this.active = mode() == PortMode.OUTPUT;
        }

        // 在这里清空，而不是在每个分支里：只有总成分支会设置它，而如果某个分支忘了清空，
        // 就会留下一个陈旧引用替另一个种类作答。
        this.general = null;

        switch (kind()) {
            case ITEM -> {
                // 槽位数随等级的平方增长，每槽上限随等级线性增长，于是 IX 级总线装的是 81 堆、
                // 每堆最多 576，而不是 9 堆 64。
                int slots = portTier().itemSlots();
                int limit = portTier().slotLimit();
                this.items = new ItemStackHandler(slots) {
                    /** 一格的容量。模式改变的是一个种类可以铺开多少格，
                     * 从不改变单格能装多少。 */
                    @Override
                    public int getSlotLimit(int slot) {
                        return limit;
                    }

                    /**
                     * 格子自身的上限，忽略物品本身能堆到多少。
                     *
                     * <p>{@link ItemStackHandler} 否则会取它与物品自身 {@code getMaxStackSize()} 中
                     * 较小的那个，于是对原版视为不可堆叠的东西，每格都被压到一——不管格子多大，一格
                     * 只放一把镐或一只桶。那是原版物品栏的规则，不是存储规则：AE 的元件统计物品数量，
                     * 完全不理会它，而这里是同一类缓冲。</p>
                     */
                    @Override
                    protected int getStackLimit(int slot, @NotNull ItemStack stack) {
                        return limit;
                    }

                    /**
                     * 取走所请求的数量，而不是一个原版堆叠的量。
                     *
                     * <p>基类实现会把请求裁剪到物品自身的堆叠上限，于是一格装着 400 把镐时，无论请求
                     * 多少都只会一把一把地给出——从端口拉取的漏斗会显得吞下的远少于它给的量。
                     * 这里唯一的限制是格子自身的上限。</p>
                     */
                    @Override
                    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                        if (amount <= 0) {
                            return ItemStack.EMPTY;
                        }
                        ItemStack existing = getStackInSlot(slot);
                        if (existing.isEmpty()) {
                            return ItemStack.EMPTY;
                        }
                        int taken = Math.min(amount, existing.getCount());
                        if (!simulate) {
                            ItemStack left = existing.copyWithCount(existing.getCount() - taken);
                            setStackInSlot(slot, left);
                        }
                        return existing.copyWithCount(taken);
                    }

                    /**
                     * 把数量写成普通 int，而不是走 {@link ItemStack#save}。
                     *
                     * <p>那条路径会让堆叠经过 {@code ItemStack.CODEC}，其 count 字段是
                     * {@code intRange(1, 99)}——一格装着 576 会在每次保存时被写成 99，其余部分悄悄丢失。
                     * 把数量存在堆叠旁边，才能让一格装下原版物品栏永远装不下的量，并且挺过往返。</p>
                     */
                    @Override
                    public @NotNull CompoundTag serializeNBT(HolderLookup.@NotNull Provider registries) {
                        CompoundTag tag = new CompoundTag();
                        ListTag list = new ListTag();
                        for (int slot = 0; slot < getSlots(); slot++) {
                            ItemStack stack = getStackInSlot(slot);
                            if (stack.isEmpty()) {
                                continue;
                            }
                            CompoundTag entry = new CompoundTag();
                            entry.putInt("Slot", slot);
                            entry.putInt("Count", stack.getCount());
                            entry.put("Stack", stack.copyWithCount(1).save(registries));
                            list.add(entry);
                        }
                        tag.put("Items", list);
                        return tag;
                    }

                    @Override
                    public void deserializeNBT(HolderLookup.@NotNull Provider registries, @NotNull CompoundTag tag) {
                        for (int slot = 0; slot < getSlots(); slot++) {
                            setStackInSlot(slot, ItemStack.EMPTY);
                        }
                        ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
                        for (int index = 0; index < list.size(); index++) {
                            CompoundTag entry = list.getCompound(index);
                            int slot = entry.getInt("Slot");
                            if (slot < 0 || slot >= getSlots()) {
                                continue;
                            }
                            ItemStack stack = ItemStack.parseOptional(registries, entry.getCompound("Stack"));
                            if (stack.isEmpty()) {
                                continue;
                            }
                            // 按格子而不是按物品截断：旧存档可能早于一次等级变化，
                            // 数量仍必须能装进这个端口。
                            int count = Math.min(entry.getInt("Count"), limit);
                            setStackInSlot(slot, stack.copyWithCount(Math.max(1, count)));
                        }
                    }

                    /**
                     * 在入口处强制执行堆叠模式。
                     *
                     * <p>这不是绘制偏好。多格模式只是更大的箱子：一个种类可以占满多个槽位，
                     * 而每格仍然只装一格的量。单格模式把一个种类限制在它落地的那个槽位，
                     * 因此它只能装一格的量，多一点都不行。</p>
                     */
                    @Override
                    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                        if (singleCell && !stack.isEmpty() && holdsTypeElsewhere(slot, stack)) {
                            return stack;
                        }
                        return super.insertItem(slot, stack, simulate);
                    }

                    @Override
                    protected void onContentsChanged(int slot) {
                        GPPortBlockEntity.this.onContentChanged();
                    }
                };
                this.fluids = null;
                this.energy = null;
                this.chemicals = null;
                this.essentia = null;
            }
            case FLUID -> {
                // 每级一个储罐，每个每级装 8000 mB。用我们自己的而不是 GT 原实现的，
                // 因为堆叠模式必须决定流体可以进哪个罐——GT 原实现的缓冲会把流体摊到每个有空位的
                // 罐里，而这正是多格模式想要的、单格模式必须阻止的行为。
                int tanks = portTier().fluidTanks();
                int capacity = portTier().tankCapacity();
                GPPortFluidStorage replacement = new GPPortFluidStorage(
                        tanks, capacity, this::isSingleCellMode);
                replacement.setChangedHook(this::onContentChanged);
                this.fluids = replacement;
                this.items = null;
                this.energy = null;
                this.chemicals = null;
                this.essentia = null;
            }
            case CHEMICAL -> {
                this.items = null;
                this.fluids = null;
                this.energy = null;
                this.chemicals = GPPortStorages.createChemical(
                        portTier().chemicalTanks(), portTier().chemicalTankCapacity(),
                        this::isSingleCellMode, this::onContentChanged);
                this.essentia = null;
            }
            case ESSENTIA -> {
                this.items = null;
                this.fluids = null;
                this.energy = null;
                this.chemicals = null;
                this.essentia = GPPortStorages.createEssentia(
                        portTier().essentiaTanks(), portTier().essentiaTankCapacity(),
                        this::isSingleCellMode, this::isActive,
                        () -> mode() == PortMode.OUTPUT, this::onContentChanged);
            }
            case ENERGY -> {
                // 发电机舱室供给与储存的量是同等级能量舱室的一半；方块自身的模式决定这个端口是哪一种。
                boolean output = mode() == PortMode.OUTPUT;
                // 用 BigInteger 而不是 int：顶级等级装的量超出 int 的表达范围，而入口处截断
                // 正是这里想要取消的天花板。
                BigInteger capacity = output
                        ? PortEnergyTiers.outputCapacityExact(portTier().level())
                        : PortEnergyTiers.capacityExact(portTier().level());
                BigInteger transfer = output
                        ? PortEnergyTiers.outputTransferExact(portTier().level())
                        : PortEnergyTiers.transferExact(portTier().level());
                // 插入按传输速率封顶，抽取不封顶。机器一次调用就取走整 tick 的开销，并把不足视为
                // “没有能量”，所以若两个方向都封顶，一旦配方开销超过端口的传输速率，它就会停机。
                GPPortEnergyStorage replacement = new GPPortEnergyStorage(capacity, transfer);
                replacement.setChangedHook(this::onContentChanged);
                this.energy = replacement;
                this.items = null;
                this.fluids = null;
                this.chemicals = null;
                this.essentia = null;
            }
            case GENERAL -> {
                // 一个部件装下每个种类的一小片。总成一次构建全部五个存储并把它们交回这里，
                // 于是普通的访问器无需改动就能继续工作。
                GPPortGeneralStorage assembly = new GPPortGeneralStorage(
                        portTier(), this::isSingleCellMode, this::isActive,
                        () -> mode() == PortMode.OUTPUT, this::onContentChanged);
                this.general = assembly;
                this.items = assembly.items();
                this.fluids = assembly.fluids();
                this.energy = assembly.energy();
                this.chemicals = assembly.chemicals();
                this.essentia = assembly.essentia();
            }
        }
    }

    /**
     * 这个 handler 是否已经在 {@code slot} 之外的槽位装着了 {@code stack} 这个种类。
     *
     * <p>只在单格模式下有意义，那里一个种类被限制在一个格子里。只有另一个槽位装着同一物品时才算
     * 命中——部分装满的槽位也算，因此当第一个格子逐渐填满时，该种类无法悄悄渗进第二个格子。</p>
     */
    private boolean holdsTypeElsewhere(int slot, ItemStack stack) {
        if (!(this.items instanceof ItemStackHandler handler)) {
            return false;
        }
        for (int index = 0; index < handler.getSlots(); index++) {
            if (index == slot) {
                continue;
            }
            ItemStack other = handler.getStackInSlot(index);
            if (!other.isEmpty() && ItemStack.isSameItemSameComponents(other, stack)) {
                return true;
            }
        }
        return false;
    }

    // ---- 容器视图，好让 Containers.dropContentsOnDestroy 能交回内容 ----
    //
    // 机器对它的控制器槽位做的是同一件事，理由也相同：那个辅助方法是读取方块实体的容器并掉落的
    // 那一个，并且以方块真正改变为守卫。在这里暴露它，意味着被打掉的端口会撒出它所装的东西，
    // 而打包成物质团发生在掉落路径本身，不必每个方块各自重造一遍。

    @Override
    public int getContainerSize() {
        return storageSlots();
    }

    @Override
    public @NotNull ItemStack getItem(int slot) {
        if (this.items != null) {
            return slot < this.items.getSlots() ? this.items.getStackInSlot(slot) : ItemStack.EMPTY;
        }
        // 流体没有物品形态；掉落路径通过下面的流体视图读取它们。
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, @NotNull ItemStack stack) {
        if (this.items != null && slot < this.items.getSlots()) {
            this.items.insertItem(slot, stack, false);
        }
    }

    @Override
    public @NotNull ItemStack removeItem(int slot, int amount) {
        if (this.items == null || slot >= this.items.getSlots()) {
            return ItemStack.EMPTY;
        }
        return this.items.extractItem(slot, amount, false);
    }

    @Override
    public @NotNull ItemStack removeItemNoUpdate(int slot) {
        return removeItem(slot, Integer.MAX_VALUE);
    }

    @Override
    public void clearContent() {
        if (this.items != null) {
            for (int slot = 0; slot < this.items.getSlots(); slot++) {
                this.items.extractItem(slot, Integer.MAX_VALUE, false);
            }
        }
    }

    @Override
    public boolean isEmpty() {
        if (this.items != null) {
            for (int slot = 0; slot < this.items.getSlots(); slot++) {
                if (!this.items.getStackInSlot(slot).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return true;
    }

    /**
     * 把端口的物品撒到地上。
     *
     * <p>只有物品会随行：流体、化学品与源质没有端口应当返还的物品形态，所以它们随方块一起消失。</p>
     */
    public void dropContentsPacked() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (this.items == null) {
            return;
        }
        for (int slot = 0; slot < this.items.getSlots(); slot++) {
            ItemStack stack = this.items.extractItem(slot, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) {
                Block.popResource(this.level, this.worldPosition, stack);
            }
        }
    }

    /** 容器视图暴露多少个槽位：物品槽位，其他种类为零。 */
    private int storageSlots() {
        return this.items == null ? 0 : this.items.getSlots();
    }

    /** 物品端口的物品 handler，其他种类为 {@code null}。 */
    @Nullable
    public IItemHandler itemHandler() {
        ensureHandler();
        return this.items;
    }

    /** 流体端口的流体 handler，其他种类为 {@code null}。 */
    @Nullable
    public IFluidHandler fluidHandler() {
        ensureHandler();
        return this.fluids;
    }

    /** 能量端口的能量存储，其他种类为 {@code null}。 */
    @Nullable
    public IEnergyStorage energyStorage() {
        ensureHandler();
        return this.energy;
    }

    /** 这个端口能装多少：物品为所有槽位之和，流体为所有储罐的 mB 之和。 */
    public int capacity() {
        return switch (kind()) {
            case ITEM -> portTier().itemSlots() * portTier().slotLimit();
            case FLUID -> portTier().fluidTanks() * portTier().tankCapacity();
            // 这里截断只是因为菜单同步的是 int；端口本身保存的是精确值。
            case ENERGY -> (mode() == PortMode.OUTPUT
                    ? PortEnergyTiers.outputCapacityExact(portTier().level())
                    : PortEnergyTiers.capacityExact(portTier().level()))
                    .min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
            case CHEMICAL -> portTier().chemicalTanks() * portTier().chemicalTankCapacity();
            case ESSENTIA -> portTier().essentiaTanks() * portTier().essentiaTankCapacity();
            // 刻意收窄；窗口用的精确值来自 #generalBytes。
            case GENERAL -> (int) Math.min(Integer.MAX_VALUE, portTier().generalBytes());
        };
    }

    /**
     * 通用总成持有多少字节，精确值。
     *
     * <p>{@link #capacity()} 承载不了它：那是通过 {@code ContainerData} 同步的，而它被写成 short。
     * 这个数值完全不同步——字节与种类上限由等级固定，等级由方块固定，所以客户端可以从自己那份方块
     * 状态推出来。只有已存数量需要传输。</p>
     */
    public long generalBytes() {
        ensureHandler();
        return this.general == null ? portTier().generalBytes() : this.general.byteBudget();
    }

    /** 通用总成持有多少种不同的东西，精确值。 */
    public int generalTypes() {
        ensureHandler();
        return this.general == null ? portTier().generalTypes() : this.general.typeBudget();
    }

    /** 总成当前持有的字节数，为五种之和。 */
    public long generalBytesUsed() {
        ensureHandler();
        return this.general == null ? 0L : this.general.bytesUsed();
    }

    /** 总成当前持有的种类数。 */
    public int generalTypesUsed() {
        ensureHandler();
        return this.general == null ? 0 : this.general.typesUsed();
    }

    /** 总成自己的存储，其他种类为 {@code null}。 */
    @Nullable
    public GPPortGeneralStorage generalStorage() {
        ensureHandler();
        return this.general;
    }

    /**
     * 这个端口接受能量的快慢，单位 FE/t。
     *
     * <p>不是能量端口时为零，这样窗口可以无条件询问并显示为空。</p>
     */
    public int inputRate() {
        if (kind() != PortKind.ENERGY) {
            return 0;
        }
        return mode() == PortMode.OUTPUT
                ? PortEnergyTiers.outputTransfer(portTier().level())
                : PortEnergyTiers.transfer(portTier().level());
    }

    /** 化学品漏斗报告的储罐数，其他种类为零。 */
    public int chemicalTankCount() {
        return kind() == PortKind.CHEMICAL ? portTier().chemicalTanks() : 0;
    }

    /** 源质端口报告的储罐数，其他种类为零。 */
    public int essentiaTankCount() {
        return kind() == PortKind.ESSENTIA ? portTier().essentiaTanks() : 0;
    }

    /** 化学品 handler，可能为 {@code null}。由调用方通过 GPPortStorages 收窄。 */
    @Nullable
    public Object chemicalStorage() {
        ensureHandler();
        return this.chemicals;
    }

    /** 源质容器，可能为 {@code null}。由调用方通过 GPPortStorages 收窄。 */
    @Nullable
    public Object essentiaStorage() {
        ensureHandler();
        return this.essentia;
    }

    /**
     * 管道网络看到的源质传输器，可能为 {@code null}。
     *
     * <p>以 {@code Object} 而不是它的 Thaumcraft 类型声明：这个访问器只会从能力 lambda 调用，
     * 而那个 lambda 本身只存在于 {@code GPPortCapabilities} 的 Thaumcraft 分支里。在这里点名那个
     * 接口，在没有该 mod 的世界里不花任何代价——这个类只会在端口实体被链接时链接，而它读取的字段
     * 仍是 {@code Object}。</p>
     */
    @Nullable
    public Object essentiaTransportObject() {
        ensureHandler();
        return this.essentia;
    }

    /** 这个端口单槽能装多少，条目的跨格数正是以此衡量。 */
    public int slotLimit() {
        return portTier().slotLimit();
    }

    /**
     * 这个端口单格能装多少，单位随端口所处理的种类而定。
     *
     * <p>物品与流体的衡量方式不同——槽位是堆叠上限，格子是储罐——所以同一个数字无法描述两者。
     * 从端口读取可以让网格的算法留在一处，而不必处处假定物品的数值。</p>
     */
    public int cellSize() {
        ensureHandler();
        return switch (kind()) {
            case ITEM -> portTier().slotLimit();
            case FLUID -> portTier().tankCapacity();
            case ENERGY -> Integer.MAX_VALUE;
            case CHEMICAL -> portTier().chemicalTankCapacity();
            case ESSENTIA -> portTier().essentiaTankCapacity();
            // 一格装着该等级的一份字节量，数量正是与它比较。
            // 不能是 1：那样一格百字节装着百个物品就会声称占用一百格，把其他种类全挤出窗口。
            case GENERAL -> this.general == null
                    ? portTier().generalCellBytes()
                    : this.general.cellBytes();
        };
    }

    /**
     * 一次服务端 tick：当这个端口激活时，执行穿透步骤。
     *
     * <p>被动端口在这里什么都不做——这正是两种设置的全部区别。激活的端口会看它正面之外的那个方块，
     * 每 tick 每处边界搬一个槽位，这是管道本可以达到的速率，也能避免一个装满的箱子在一 tick 内被抽干。</p>
     *
     * <p>这里的 {@code null} 含义与能力那边不同：能力把 {@code null} 当作“机器在询问”，而这里是在
     * 询问世界，所以正面总是被显式解析出来。</p>
     */
    public void serverTick() {
        // 被停用的端口什么都不做，包括穿透它的正面：运行开关是机器对这个部件是否参与的自有表态，
        // 在这里遵守却不在穿透处遵守，会让一个“已停用”的端口继续搬运物品。
        if (!this.active || !this.enabled || this.level == null || this.level.isClientSide) {
            return;
        }
        // 物品与流体每隔若干 tick 以等级对应的步长移动：便宜的端口刻意慢，所以 ULV 舱室不可能像 UV
        // 那样迅速清空一个箱子。能量不受此限——它的速率本身就是每 tick 的数值——所以倒计时只约束
        // 前两者。
        boolean stepDue = --this.reachCountdown <= 0;
        if (stepDue) {
            this.reachCountdown = portTier().reachInterval();
        }

        Direction front = front();
        BlockPos target = this.worldPosition.relative(front);
        if (!this.level.isLoaded(target)) {
            return;
        }

        switch (kind()) {
            case ITEM -> {
                if (stepDue) {
                    reachItems(target, front);
                }
            }
            case FLUID -> {
                if (stepDue) {
                    reachFluids(target, front);
                }
            }
            case ENERGY -> reachEnergy(target, front);
            case ESSENTIA -> {
                if (stepDue) {
                    reachEssentia(target, front);
                }
            }
            case CHEMICAL -> {
                if (stepDue) {
                    reachChemicals(target, front);
                }
            }
            case GENERAL -> {
                // 总成能装的一切，一步走完。能量不受倒计时限制：它的速率本身就是每 tick 的数值，
                // 与专用端口相同。
                if (stepDue) {
                    reachItems(target, front);
                    reachFluids(target, front);
                    reachChemicals(target, front);
                    reachEssentia(target, front);
                }
                reachEnergy(target, front);
            }
        }
    }

    /**
     * 穿过正面搬运一个槽位的物品。
     *
     * <p>输入拉取，输出推送。两侧都从世界解析，而不是从本端口自己的 handler 取，所以对面就是那里
     * 恰好存在的方块。</p>
     */
    private void reachItems(BlockPos target, Direction front) {
        IItemHandler ours = itemHandler();
        if (ours == null) {
            return;
        }
        IItemHandler theirs = null;
        if (this.level != null) {
            theirs = this.level.getCapability(
                    Capabilities.ItemHandler.BLOCK, target, front.getOpposite());
        }
        if (theirs == null) {
            return;
        }

        int budget = portTier().reachItems();
        boolean input = mode() == PortMode.INPUT;
        IItemHandler from = input ? theirs : ours;
        IItemHandler to = input ? ours : theirs;
        for (int slot = 0; slot < from.getSlots() && budget > 0; slot++) {
            ItemStack stack = from.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack offer = stack.copyWithCount(Math.min(stack.getCount(), budget));
            ItemStack leftover = insertInto(to, offer);
            int moved = offer.getCount() - leftover.getCount();
            if (moved <= 0) {
                continue;
            }
            from.extractItem(slot, moved, false);
            budget -= moved;
        }
    }

    /**
     * 把 {@code stack} 交给一个 handler，返回没能被接受的量。
     *
     * <p>逐个槽位插入，好让部分装满的目标留下余量，而这份余量正是必须留在源头的数量。</p>
     */
    private static ItemStack insertInto(IItemHandler handler, ItemStack stack) {
        ItemStack remaining = stack.copy();
        for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    /** {@link #reachItems} 的流体对应物。 */
    private void reachFluids(BlockPos target, Direction front) {
        IFluidHandler ours = this.fluids;
        if (ours == null) {
            return;
        }
        IFluidHandler theirs = null;
        if (this.level != null) {
            theirs = this.level.getCapability(
                    Capabilities.FluidHandler.BLOCK, target,
                    front.getOpposite());
        }
        if (theirs == null) {
            return;
        }

        IFluidHandler from = mode() == PortMode.INPUT ? theirs : ours;
        IFluidHandler to = mode() == PortMode.INPUT ? ours : theirs;

        // 一份跨所有储罐共享的预算，于是一步可以带走好几种流体——由混合管道供料的舱室，
        // 不能把整步都花在恰好位于 0 号罐的那种流体上。
        int budget = portTier().reachFluid();
        for (int tank = 0; tank < from.getTanks() && budget > 0; tank++) {
            FluidStack held = from.getFluidInTank(tank);
            if (held.isEmpty()) {
                continue;
            }
            FluidStack offer = held.copyWithAmount(Math.min(held.getAmount(), budget));
            int taken = to.fill(offer, IFluidHandler.FluidAction.EXECUTE);
            if (taken <= 0) {
                continue;
            }
            from.drain(offer.copyWithAmount(taken), IFluidHandler.FluidAction.EXECUTE);
            budget -= taken;
        }
    }

    /**
     * {@link #reachItems} 的源质对应物。
     *
     * <p>源质按要素而不是按槽位寻址，所以遍历是针对 id 的：输出提供它所持有的，输入询问邻居有什么。
     * 两侧都走 Thaumcraft 的能力，ME 接口的访问卡读的也是它。</p>
     */
    private void reachEssentia(BlockPos target, Direction front) {
        // 存储是延迟构建的，所以走访问器而不是直接读字段：加载后的第一个 tick，这里还是 null。
        ensureHandler();
        Object storage = this.essentia;
        if (storage == null || this.level == null) {
            return;
        }
        Direction side = front.getOpposite();
        boolean input = mode() == PortMode.INPUT;
        int budget = portTier().reachItems();
        List<ResourceLocation> aspects = input
                ? GPPortStorages.neighbourEssentiaAspects(this.level, target, side)
                : GPPortStorages.essentiaAspects(storage);
        for (ResourceLocation aspect : aspects) {
            if (budget <= 0) {
                break;
            }
            long moved = GPPortStorages.reachEssentia(
                    storage, aspect, budget, this.level, target, side, input);
            if (moved > 0) {
                budget -= (int) Math.min(moved, budget);
            }
        }
    }

    /**
     * {@link #reachItems} 的化学品对应物。
     *
     * <p>化学品按化学品而不是按槽位寻址，所以输出遍历它所持有的，输入询问邻居有什么——
     * 形状与源质那条路径相同。</p>
     */
    private void reachChemicals(BlockPos target, Direction front) {
        ensureHandler();
        Object storage = this.chemicals;
        if (storage == null || this.level == null) {
            return;
        }
        Direction side = front.getOpposite();
        boolean input = mode() == PortMode.INPUT;
        long budget = portTier().reachFluid();
        List<ResourceLocation> chemicals = input
                ? GPPortStorages.neighbourChemicalIds(this.level, target, side)
                : GPPortStorages.chemicalIds(storage);
        for (ResourceLocation chemical : chemicals) {
            if (budget <= 0) {
                break;
            }
            long moved = GPPortStorages.reachChemical(
                    storage, chemical, budget, this.level, target, side, input);
            if (moved > 0) {
                budget -= Math.min(moved, budget);
            }
        }
    }

    /** {@link #reachItems} 的能量对应物：每 tick 一个固定切片，方向均可。 */
    private void reachEnergy(BlockPos target, Direction front) {
        if (this.energy == null) {
            return;
        }
        var capability = Capabilities.EnergyStorage.BLOCK;
        IEnergyStorage theirs =
                null;
        if (this.level != null) {
            theirs = this.level.getCapability(capability, target, front.getOpposite());
        }
        if (theirs == null) {
            return;
        }
        // 能量没有自己的慢节奏：该等级的传输速率*就是*每 tick 的数值，在平衡各等级时就已确定，
        // 所以它每 tick 搬运一次，而不是像物品和流体那样隔一段才走一大步。
        int rate = inputRate();
        if (rate <= 0) {
            return;
        }

        if (mode() == PortMode.INPUT) {
            // 拉取：向邻居索取一份，在这里试着放入。
            int wanted = theirs.extractEnergy(rate, true);
            if (wanted <= 0) {
                return;
            }
            int accepted = this.energy.receiveEnergy(wanted, false);
            if (accepted > 0) {
                theirs.extractEnergy(accepted, false);
            }
        } else {
            int wanted = this.energy.extractEnergy(rate, true);
            if (wanted <= 0) {
                return;
            }
            int accepted = theirs.receiveEnergy(wanted, false);
            if (accepted > 0) {
                this.energy.extractEnergy(accepted, false);
            }
        }
    }

    /** 这个端口是否穿透自己的正面，而不是等着被访问。 */
    public boolean isActive() {
        return this.active;
    }

    /** 翻转穿透行为，并通知附近的客户端。 */
    public void toggleActive() {
        this.active = !this.active;
        onContentChanged();
    }

    /** 每个条目是否各占一格，而不是按所需跨占多格。 */
    public boolean isSingleCellMode() {
        return this.singleCell;
    }

    /**
     * 翻转布局并通知附近的客户端。
     *
     * <p>什么都不会重建。总成的各个存储都是整个布局的大小，并向开关询问每个种类可以填满其中多少，
     * 所以这次翻转在下一次写入时生效。重建会在外面的管道和样板供应器仍握着旧对象时交出新的存储对象
     * ——那读起来就像“一按开关就把东西全吃掉了”，因为内容其实进了一个再也没人读取的缓冲。</p>
     */
    public void toggleSingleCell() {
        this.singleCell = !this.singleCell;
        onContentChanged();
    }

    /** 这个端口当前是否参与机器。 */
    public boolean isEnabled() {
        return this.enabled;
    }

    /**
     * 总成在其频道中是否算作能量输入舱室。
     *
     * <p>五个单种类端口上恒为 true：专用能量舱室按构造就是舱室，而这个开关只属于总成。</p>
     */
    public boolean joinsEnergyChannel() {
        return this.joinsEnergyChannel;
    }

    /** 翻转该项，并通知附近的客户端。 */
    public void toggleJoinsEnergyChannel() {
        this.joinsEnergyChannel = !this.joinsEnergyChannel;
        onContentChanged();
    }

    /** 打开或关闭参与状态，并通知附近的客户端，好让按钮跟上。 */
    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        onContentChanged();
    }

    /** 工具槽位，一个物品。 */
    public IItemHandler toolSlot() {
        return this.toolSlot;
    }

    /** 过滤槽位，一个物品。 */
    public IItemHandler filterSlot() {
        return this.filterSlot;
    }

    /**
     * 要显示的名称，可能是玩家的，也可能是方块自己的。
     *
     * <p>每个等级都有自己的键：每个等级是独立的方块，所以名称会说明它是哪一个——看着两个端口的玩家
     * 没有别的办法分辨 ULV 和 UV 的。与等级无关的键保留作为回退，这样翻译不全的构建仍能给出方块名，
     * 而不是打印原始键。</p>
     */
    @Override
    public @NotNull Component getDisplayName() {
        if (this.customName != null) {
            return this.customName;
        }
        String base = "block.goldenparadigm.gt_port_"
                + kind().id() + "_" + mode().name().toLowerCase(Locale.ROOT);
        String key = base + "_" + portTier().id();
        return Language.getInstance().has(key)
                ? Component.translatable(key) : Component.translatable(base);
    }

    /** 玩家给的名字，端口仍用默认名时为 {@code null}。 */
    @Nullable
    @Override
    public Component getCustomName() {
        return this.customName;
    }

    /** 玩家是否重命名过这个端口。提示框类 mod 用它给面板起标题。 */
    @Override
    public boolean hasCustomName() {
        return this.customName != null;
    }

    /**
     * 当这个端口被提及而非显示时所用的名称。
     *
     * <p>与 {@link #getDisplayName()} 是同一个值；{@code Nameable} 两者都要，而机器对它们的回答相同，
     * 所以无论某个 mod 取用哪一个，两者都一致。</p>
     */
    @Override
    public @NotNull Component getName() {
        return getDisplayName();
    }

    /**
     * 重命名端口，传入 {@code null} 时恢复默认措辞。
     *
     * <p>空名字是清除覆盖，而不是存下一行空白，这正是玩家删掉文本时所期望的。</p>
     */
    public void setCustomName(@Nullable Component name) {
        this.customName = name;
        onContentChanged();
    }

    /** {@code mode} 字段的文本。 */
    public String modeText() {
        return this.mode;
    }

    /** {@code channel} 字段的文本。 */
    public String channelText() {
        return this.channel;
    }

    /** {@code priority} 字段的文本。 */
    public String priorityText() {
        return this.priority;
    }

    /**
     * 解析后的优先级：越大越先使用。
     *
     * <p>任何不是整数的值都读作零，与字段的初始默认值相同。端口永远不会因为值不好而被排除；
     * 它只是与中性组一起排序，对一次笔误来说这是最不令人意外的结果。</p>
     */
    public int priority() {
        try {
            return Integer.parseInt(this.priority.trim());
        } catch (NumberFormatException unparseable) {
            return 0;
        }
    }

    /**
     * 保存三个自由输入框之一。
     *
     * <p>裁剪并净化，而不是信任客户端：值来自一个文本框，只在那边强制的长度限制仍然会让改动过的
     * 客户端存下任何东西。</p>
     *
     * <p>频道字段在保存时被规范化。无法解析的文本变成 {@code "0"}，即通配符，而包含通配符的列表会
     * 收敛为它本身——存下的值随后被窗口回显，所以打错的字段会显示出修正结果，而不是一边悄悄按通配符
     * 工作、一边仍读起来像别的东西。</p>
     */
    public void setText(Field field, String value) {
        // 运行期间对频道的修改会被拒绝而不是应用：合成本是按端口当时的状态匹配的，
        // 此刻重新编组会把它的产物改投别处。
        if (field == Field.CHANNEL && this.channelLocked) {
            return;
        }
        String text = value.length() > TEXT_LIMIT ? value.substring(0, TEXT_LIMIT) : value;
        if (field == Field.NAME) {
            // 名称不是自由计数器：它是端口的身份，所以空输入框是把默认措辞放回去，
            // 而不是让端口没有名字。
            this.customName = text.isBlank() ? null : Component.literal(text);
            onContentChanged();
            return;
        }
        if (field == Field.CHANNEL) {
            text = GPPortChannels.normalise(text);
        }
        switch (field) {
            case MODE -> this.mode = text;
            case CHANNEL -> this.channel = text;
            case PRIORITY -> this.priority = text;
        }
        setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** 频道字段当前是否被进行中的合成冻结。 */
    public boolean isChannelLocked() {
        return this.channelLocked;
    }

    /**
     * 冻结或解冻频道字段。
     *
     * <p>由机器在合成开始与结束时调用。窗口读取它来把字段置灰，而 {@link #setText} 会直接拒绝这次
     * 修改，所以陈旧的数据包也无法溜进来。</p>
     */
    public void setChannelLocked(boolean locked) {
        if (this.channelLocked == locked) {
            return;
        }
        this.channelLocked = locked;
        onContentChanged();
    }

    /** 这个端口参与哪些频道，从其字段解析而来。 */
    public List<Integer> channels() {
        return GPPortChannels.effective(this.channel);
    }

    /**
     * 这个端口服务于哪些模式，从其字段解析而来。
     *
     * <p>语法与频道字段相同，通配规则也相同：{@code 0} 表示“所有模式”。机器寻找工作会按模式给端口
     * 分组，所以共享同一模式的一组端口就是属于一组的那组端口。</p>
     */
    public List<Integer> modes() {
        return GPPortChannels.effective(this.mode);
    }

    /** 这个端口是否加入 {@code channel} 对应的分组。 */
    public boolean joinsChannel(int channel) {
        return GPPortChannels.joins(this.channel, channel);
    }

    /** 这三个自由输入框之一。 */
    public enum Field {
        NAME,
        MODE,
        CHANNEL,
        PRIORITY
    }

    /**
     * 这个端口当前持有的内容，以窗口可以列出的反应堆叠表示。
     *
     * <p>物品端口为每个有内容的槽位贡献一条，流体端口为其唯一的储罐贡献一条。两侧都作答：客户端读
     * 自己的实体，而变化钩子会让它保持最新，所以这张列表不需要自己的同步通道。</p>
     */
    public List<GPRecipeStack> contents() {
        ensureHandler();
        List<GPRecipeStack> rows = new ArrayList<>();
        switch (kind()) {
            case ITEM -> {
                if (this.items == null) {
                    break;
                }
                for (int slot = 0; slot < this.items.getSlots(); slot++) {
                    ItemStack stack = this.items.getStackInSlot(slot);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    // 组件一并带上：端口里装的是玩家放进去的东西，而用过的冷却液单元与全新的只在
                    // 储存的热量组件上不同。只显示 id 会让每个用过的部件在窗口里看起来都是新的。
                    rows.add(GPRecipeStack.item(stack));
                }
            }
            case FLUID -> {
                if (this.fluids == null) {
                    break;
                }
                // 遍历每个储罐，而不只是第一个：舱室每级一个储罐，而混合供料
                // ——一个罐装水、另一个装岩浆——正是那些额外储罐的用途。
                for (int tank = 0; tank < this.fluids.getTanks(); tank++) {
                    FluidStack stack = this.fluids.getFluidInTank(tank);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    rows.add(new GPRecipeStack(GPRecipeStack.Kind.FLUID,
                            BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                            stack.getAmount(), null));
                }
            }
            case CHEMICAL -> rows.addAll(GPPortStorages.chemicalContents(this.chemicals));
            case ESSENTIA -> rows.addAll(GPPortStorages.essentiaContents(this.essentia));
            case GENERAL -> {
                // 有堆叠形态的那四种，顺序与其他窗口列出的相同。
                // 能量刻意略去：它没有堆叠可以绘制，也不计入总成的字节——它保持自己独立的存储。
                if (this.items != null) {
                    for (int slot = 0; slot < this.items.getSlots(); slot++) {
                        ItemStack stack = this.items.getStackInSlot(slot);
                        if (!stack.isEmpty()) {
                            rows.add(GPRecipeStack.item(stack));
                        }
                    }
                }
                if (this.fluids != null) {
                    for (int tank = 0; tank < this.fluids.getTanks(); tank++) {
                        FluidStack stack = this.fluids.getFluidInTank(tank);
                        if (stack.isEmpty()) {
                            continue;
                        }
                        rows.add(new GPRecipeStack(GPRecipeStack.Kind.FLUID,
                                BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                                stack.getAmount(), null));
                    }
                }
                rows.addAll(GPPortStorages.chemicalContents(this.chemicals));
                rows.addAll(GPPortStorages.essentiaContents(this.essentia));
            }
            case ENERGY -> {
            }
        }
        return rows;
    }

    /** 端口自己的模式，从其方块读取。 */
    public PortMode mode() {
        return getBlockState().getBlock() instanceof GPPortBlock port
                ? port.mode() : PortMode.INPUT;
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, @NotNull Inventory inventory, @NotNull Player player) {
        // 在某个东西不附带额外数据包打开这个 provider 时会走到这里；
        // 通常构建菜单的是方块点击处理所用的那条数据包路径。
        return new GPPortMenu(id, inventory, this.worldPosition, kind(),
                itemHandler() == null ? 0 : Objects.requireNonNull(itemHandler()).getSlots());
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
        // 内容随方块实体更新一起传输。没有它，客户端那份副本会一直是空的，
        // 于是物品端口无论装得多满都显得是空的。
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        ensureHandler();
        tag.putString(TAG_MODE, this.mode);
        tag.putString(TAG_CHANNEL, this.channel);
        tag.putString(TAG_PRIORITY, this.priority);
        tag.putBoolean(TAG_ENABLED, this.enabled);
        tag.putBoolean(TAG_SINGLE_CELL, this.singleCell);
        tag.putBoolean(TAG_ACTIVE, this.active);
        tag.putBoolean(TAG_ENERGY_CHANNEL, this.joinsEnergyChannel);
        if (this.customName != null) {
            tag.putString(TAG_CUSTOM_NAME,
                    Component.Serializer.toJson(this.customName, registries));
        }
        tag.put(TAG_TOOL, this.toolSlot.serializeNBT(registries));
        tag.put(TAG_FILTER, this.filterSlot.serializeNBT(registries));
        if (this.general != null) {
            // 放在最前：总成有每个种类的存储，否则下面那条单存储链会在物品分支抓住它，
            // 丢掉另外四个。
            tag.put(TAG_CONTENT, this.general.save(registries));
        } else if (this.items instanceof ItemStackHandler handler) {
            tag.put(TAG_CONTENT, handler.serializeNBT(registries));
        } else if (this.fluids instanceof GPPortFluidStorage buffer) {
            tag.put(TAG_CONTENT, buffer.save(registries));
        } else if (this.energy instanceof GPPortEnergyStorage storage) {
            CompoundTag content = new CompoundTag();
            storage.save(content);
            tag.put(TAG_CONTENT, content);
        } else if (this.chemicals != null) {
            tag.put(TAG_CONTENT, GPPortStorages.saveChemical(this.chemicals, registries));
        } else if (this.essentia != null) {
            tag.put(TAG_CONTENT, GPPortStorages.saveEssentia(this.essentia, registries));
        }
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);

        // 标签缺失时字段取默认值而不是留空：一个在此状态存在之前放置的端口，或一个没带数据交过来的
        // 端口，仍必须显示面板的默认值。
        this.mode = tag.contains(TAG_MODE) ? tag.getString(TAG_MODE) : DEFAULT_TEXT;
        this.channel = tag.contains(TAG_CHANNEL) ? tag.getString(TAG_CHANNEL) : DEFAULT_TEXT;
        this.priority = tag.contains(TAG_PRIORITY) ? tag.getString(TAG_PRIORITY) : DEFAULT_TEXT;
        this.enabled = !tag.contains(TAG_ENABLED) || tag.getBoolean(TAG_ENABLED);
        // 存下的值总是胜过方向默认值：这个端口已经被配置过了。
        this.singleCell = tag.contains(TAG_SINGLE_CELL)
                ? tag.getBoolean(TAG_SINGLE_CELL)
                : mode() == PortMode.INPUT;
        this.active = tag.contains(TAG_ACTIVE)
                ? tag.getBoolean(TAG_ACTIVE)
                : mode() == PortMode.OUTPUT;
        // 默认开启：玩家放下的一个用来传电的部件，就是他期望能传电的。
        this.joinsEnergyChannel = !tag.contains(TAG_ENERGY_CHANNEL)
                || tag.getBoolean(TAG_ENERGY_CHANNEL);

        // 在字段之后构建，而不是之前。总成按堆叠模式决定自己的格子数，所以先构建会把默认值交给它，
        // 接着才加载按另一种模式写下的载荷：格子与存下的对不上，于是每次重载回来内容都是乱序或空的。
        ensureHandler();
        try {
            this.customName = tag.contains(TAG_CUSTOM_NAME)
                    ? Component.Serializer.fromJson(tag.getString(TAG_CUSTOM_NAME), registries)
                    : null;
        } catch (RuntimeException malformed) {
            // 一个手工改过或损坏的名字不能把整个方块实体一起拖垮。
            this.customName = null;
        }
        if (tag.contains(TAG_TOOL)) {
            this.toolSlot.deserializeNBT(registries, tag.getCompound(TAG_TOOL));
        }
        if (tag.contains(TAG_FILTER)) {
            this.filterSlot.deserializeNBT(registries, tag.getCompound(TAG_FILTER));
        }

        if (!tag.contains(TAG_CONTENT)) {
            return;
        }
        CompoundTag content = tag.getCompound(TAG_CONTENT);
        if (this.general != null) {
            this.general.load(content, registries);
        } else if (this.items instanceof ItemStackHandler handler) {
            handler.deserializeNBT(registries, content);
        } else if (this.fluids instanceof GPPortFluidStorage buffer) {
            buffer.load(content, registries);
        } else if (this.energy instanceof GPPortEnergyStorage storage) {
            storage.load(content);
        } else if (this.chemicals != null) {
            GPPortStorages.loadChemical(this.chemicals, content, registries);
        } else if (this.essentia != null) {
            GPPortStorages.loadEssentia(this.essentia, content, registries);
        }
    }
}
