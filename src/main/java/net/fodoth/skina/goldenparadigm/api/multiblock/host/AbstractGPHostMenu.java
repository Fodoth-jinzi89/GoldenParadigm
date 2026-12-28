package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 基础化学反应釜的容器菜单。
 *
 * <p>布局沿用原版箱子，只是面板更宽：玩家背包保持通常的十八像素间距并从 {@code (9, 95)} 开始，
 * 快捷栏位于 {@code (9, 153)}，反应釜在 {@code (180, 146)} 增加一个控制器槽。
 * 槽坐标是物品位置，因此每个都是其十八像素槽框左上角像素加一。</p>
 *
 * <p>反应釜有意是单槽容器。它保存机器自己的控制器物品，以便破坏方块时能归还其中存放的东西；
 * {@code Containers.dropContentsOnDestroy} 读取的正是这个视图。该槽与普通存储一样可叠放，
 * 上限为 {@link AbstractGPHostBE#CONTROLLER_SLOT_LIMIT}。</p>
 *
 * <p>反应釜内部不缓冲能量，
 * 此处报告的合计来自已装配结构的能源输入端口。菜单只把它们镜像到客户端，
 * 拆成两个 short，因为 {@code ClientboundContainerSetDataPacket} 会把值截断到十六位。</p>
 */
public abstract class AbstractGPHostMenu extends AbstractContainerMenu {

    /** 与 {@code AbstractGPHostScreen} 共用的控件标识。 */
    public static final int BUTTON_TOGGLE_LOCK = 0;
    public static final int BUTTON_TOGGLE_VOID = 1;
    public static final int BUTTON_TOGGLE_BATCH = 2;
    public static final int BUTTON_REFRESH = 3;
    public static final int BUTTON_TOGGLE_RUNNING = 4;
    public static final int BUTTON_DISMANTLE = 5;
    /** 第四个附加开关，画在批次模式旁边。 */
    public static final int BUTTON_TOGGLE_ISOLATE = 6;

    public static final int DATA_STORED_LO = 0;
    public static final int DATA_STORED_HI = 1;
    public static final int DATA_CAPACITY_LO = 2;
    public static final int DATA_CAPACITY_HI = 3;
    public static final int DATA_FLAGS = 4;
    public static final int DATA_RATE_LO = 5;
    public static final int DATA_RATE_HI = 6;
    /** {@link GPHostStatus} 的序号，供界面组织状态行的措辞。 */
    public static final int DATA_STATUS = 7;
    public static final int DATA_PROGRESS = 8;
    public static final int DATA_LENGTH = 9;
    /** 正在进行的合成所属的组，没有时为 {@link #NO_CHANNEL}。 */
    public static final int DATA_CHANNEL = 10;
    /** 机器最多可超频多少；{@code -1} 表示无上限。 */
    public static final int DATA_OVERCLOCK = 11;
    /** 并行上限；{@code 0} 表示"总是最大"。 */
    public static final int DATA_PARALLEL = 12;
    /** 最便宜的被拒配方成本，与能量计数一样拆成两半。 */
    public static final int DATA_REFUSED_LO = 13;
    public static final int DATA_REFUSED_HI = 14;
    /** 产能机器的热值缓存，按四个 16 位段同步（64 位 long）。 */
    public static final int DATA_FUEL_0 = 15;
    public static final int DATA_FUEL_1 = 16;
    public static final int DATA_FUEL_2 = 17;
    public static final int DATA_FUEL_3 = 18;
    /** 结构失败诊断类型，{@link GPHostStructureProblem.Kind} 的序号。 */
    public static final int DATA_PROBLEM_KIND = 19;
    public static final int DATA_PROBLEM_X_LO = 20;
    public static final int DATA_PROBLEM_X_HI = 21;
    public static final int DATA_PROBLEM_Y_LO = 22;
    public static final int DATA_PROBLEM_Y_HI = 23;
    public static final int DATA_PROBLEM_Z_LO = 24;
    public static final int DATA_PROBLEM_Z_HI = 25;
    public static final int DATA_PROBLEM_BLOCK_LO = 26;
    public static final int DATA_PROBLEM_BLOCK_HI = 27;
    public static final int DATA_PROBLEM_COUNT = 28;
    public static final int DATA_PROBLEM_REQUIRED = 29;
    public static final int DATA_COUNT = 30;

    /** "无频道"的哨兵值：真实频道可以是任意 int，因此需要带外的值。 */
    public static final int NO_CHANNEL = Integer.MIN_VALUE;

    /** 机器状态每秒向客户端镜像一次。 */
    public static final int DATA_SYNC_INTERVAL_TICKS = 20;

    /** 距下次周期同步的 tick 数；从零开始，使第一次广播就填充数据。 */
    private int dataSyncCountdown;

    public static final int FLAG_LOCK_RECIPE = 1;
    public static final int FLAG_VOID_OUTPUT = 1 << 1;
    public static final int FLAG_BATCH_MODE = 1 << 2;
    public static final int FLAG_RUNNING = 1 << 3;
    public static final int FLAG_ISOLATE_INPUT = 1 << 4;

    private static final int MACHINE_SLOT = 0;
    private static final int PLAYER_START = 1;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = PLAYER_START + 36;

    private static final int CONTROLLER_SLOT_X = 180;
    private static final int CONTROLLER_SLOT_Y = 146;
    private static final int INVENTORY_X = 9;
    private static final int INVENTORY_Y = 95;
    private static final int HOTBAR_Y = 153;
    private static final int SLOT_PITCH = 18;

    private final Container container;

    @Nullable
    private final AbstractGPHostBE tile;

    private final ContainerData data = new SimpleContainerData(DATA_COUNT);

    /**
     * 第二种机器使用的构造器。
     *
     * <p>菜单类型决定客户端打开哪个窗口类，因此高级反应釜必须传入自己的类型；下面的一切都是共用的。</p>
     */
    protected AbstractGPHostMenu(MenuType<?> type, int containerId, Inventory inventory,
                               Container container,
                               @Nullable AbstractGPHostBE tile) {
        super(type, containerId);
        this.container = container;
        this.tile = tile;

        this.addSlot(new GPMenuControllerSlot(container, MACHINE_SLOT, CONTROLLER_SLOT_X, CONTROLLER_SLOT_Y));

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(inventory, column + row * 9 + 9,
                        INVENTORY_X + column * SLOT_PITCH, INVENTORY_Y + row * SLOT_PITCH));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(inventory, column,
                    INVENTORY_X + column * SLOT_PITCH, HOTBAR_Y));
        }

        this.addDataSlots(this.data);
    }

    protected static Container resolveContainer(Inventory inventory, BlockPos pos) {
        AbstractGPHostBE tile = resolveTile(inventory, pos);
        return tile != null ? tile : new SimpleContainer(1);
    }

    @Nullable
    protected static AbstractGPHostBE resolveTile(Inventory inventory, BlockPos pos) {
        return inventory.player.level().getBlockEntity(pos)
                instanceof AbstractGPHostBE tile ? tile : null;
    }

    /** 机器未提供方块实体时的回退名称键。 */
    protected abstract String nameKey();

    public Component getDisplayName() {
        return this.tile != null
                ? this.tile.getDisplayName()
                : Component.translatable(nameKey());
    }

    public int getEnergyStored() {
        return combine(DATA_STORED_LO, DATA_STORED_HI);
    }

    public int getEnergyCapacity() {
        return combine(DATA_CAPACITY_LO, DATA_CAPACITY_HI);
    }

    /** 机器每 tick 可接受的能量的总量，按其能源输入端口求和。 */
    public int getInputEnergyRate() {
        return combine(DATA_RATE_LO, DATA_RATE_HI);
    }

    /** 机器当前状态，用于标题下方那一行。 */
    public GPHostStatus getStatus() {
        int ordinal = this.data.get(DATA_STATUS);
        GPHostStatus[] values = GPHostStatus.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : GPHostStatus.IDLE;
    }

    /** 结构不完整时由服务端诊断出的具体原因；没有诊断时为 {@link GPHostStructureProblem#NONE}。 */
    public GPHostStructureProblem getStructureProblem() {
        int ordinal = this.data.get(DATA_PROBLEM_KIND);
        GPHostStructureProblem.Kind[] kinds = GPHostStructureProblem.Kind.values();
        GPHostStructureProblem.Kind kind =
                ordinal >= 0 && ordinal < kinds.length ? kinds[ordinal]
                        : GPHostStructureProblem.Kind.NONE;
        if (kind == GPHostStructureProblem.Kind.NONE) {
            return GPHostStructureProblem.NONE;
        }
        BlockPos pos = kind == GPHostStructureProblem.Kind.EXPECTED_BLOCK
                ? new BlockPos(combine(DATA_PROBLEM_X_LO, DATA_PROBLEM_X_HI),
                        combine(DATA_PROBLEM_Y_LO, DATA_PROBLEM_Y_HI),
                        combine(DATA_PROBLEM_Z_LO, DATA_PROBLEM_Z_HI))
                : null;
        int blockId = combine(DATA_PROBLEM_BLOCK_LO, DATA_PROBLEM_BLOCK_HI);
        Block block = blockId < 0 ? null
                : BuiltInRegistries.BLOCK.getHolder(blockId)
                        .map(Holder.Reference::value).orElse(null);
        int count = this.data.get(DATA_PROBLEM_COUNT) & 0xFFFF;
        int required = this.data.get(DATA_PROBLEM_REQUIRED) & 0xFFFF;
        return new GPHostStructureProblem(kind, pos, block, count, required, null);
    }

    /** 产能机器当前的热值缓存（FE）；耗能机器恒为 0。 */
    public long getFuelBuffer() {
        long value = 0L;
        for (int index = 0; index < 4; index++) {
            value |= ((long) (this.data.get(DATA_FUEL_0 + index) & 0xFFFF)) << (16 * index);
        }
        return value;
    }

    /** 机器的位置，本侧没有方块实体时为 {@code null}。 */
    @Nullable
    public BlockPos getMachinePos() {
        return this.tile == null ? null : this.tile.getBlockPos();
    }

    /** 当前配方已过去的 tick 数。 */
    public int getRecipeProgress() {
        return this.data.get(DATA_PROGRESS);
    }

    /** 当前配方的时长（tick）。 */
    public int getRecipeLength() {
        return this.data.get(DATA_LENGTH);
    }

    /** 正在进行的合成所属的组，机器空闲时为 {@code null}。 */
    @Nullable
    public Integer getActiveChannel() {
        int value = this.data.get(DATA_CHANNEL);
        return value == NO_CHANNEL ? null : value;
    }

    /**
     * 能量槽已填充的格数，总量为填充贴图提供的二十格。
     *
     * <p>每格代表百分之五，因此格数是百分比除以五向下取整：
     * 百分之七点亮一格，百分之九十九点亮十九格。</p>
     */
    public int getEnergyCells() {
        int capacity = getEnergyCapacity();
        int stored = getEnergyStored();
        if (capacity <= 0 || stored <= 0) {
            return 0;
        }
        long cells = (long) stored * 20L / capacity;
        return (int) Math.min(20L, cells);
    }

    public boolean isLockRecipe() {
        return hasFlag(FLAG_LOCK_RECIPE);
    }

    public boolean isVoidOutput() {
        return hasFlag(FLAG_VOID_OUTPUT);
    }

    public boolean isBatchMode() {
        return hasFlag(FLAG_BATCH_MODE);
    }

    public boolean isRunning() {
        return hasFlag(FLAG_RUNNING);
    }

    /** 机器是否处于"输入隔离"状态；面板上的按钮用于切换。 */
    public boolean isIsolateInput() {
        return hasFlag(FLAG_ISOLATE_INPUT);
    }

    private boolean hasFlag(int flag) {
        return (this.data.get(DATA_FLAGS) & flag) != 0;
    }

    private int combine(int lowIndex, int highIndex) {
        int low = this.data.get(lowIndex) & 0xFFFF;
        int high = this.data.get(highIndex) & 0xFFFF;
        return (high << 16) | low;
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int id) {
        if (this.tile == null) {
            return false;
        }
        boolean handled = this.tile.handleMenuButton(player, id);
        // 开关、标志与能量合计都可能在不动任何槽的情况下变化，
        // 因此立刻推送一份新快照，而不是等下一次周期同步。
        forceSync();
        return handled;
    }

    /**
     * 每 {@value #DATA_SYNC_INTERVAL_TICKS} tick 一次，把机器状态周期性镜像到客户端。
     *
     * <p>原版每 tick 调用一次，而 {@code SimpleContainerData.set} 会无条件把槽标脏，
     * 因此在这里写值会每 tick 发送五个包，即使什么都没有变。
     * 这些值的变化速度只跟机器自己十秒一次的结构扫描与端口能量相当，
     * 因此一秒一次的节奏足够，也能让流量保持平稳。</p>
     */
    @Override
    public void broadcastChanges() {
        if (this.tile != null) {
            // 配方运行时状态行会走动，因此每 tick 都刷新。
            // 这些槽只是两个字节与一个序号，比能量合计便宜得多。
            syncStatus();
            if (--this.dataSyncCountdown <= 0) {
                syncData();
                this.dataSyncCountdown = DATA_SYNC_INTERVAL_TICKS;
            }
        }
        super.broadcastChanges();
    }

    /** 只镜像状态行；每 tick 执行也足够便宜。 */
    private void syncStatus() {
        assert this.tile != null;
        this.data.set(DATA_STATUS, this.tile.getStatus().ordinal());
        this.data.set(DATA_PROGRESS, this.tile.getRecipeProgress());
        this.data.set(DATA_LENGTH, this.tile.getRecipeLength());
        Integer channel = this.tile.activeChannel();
        this.data.set(DATA_CHANNEL, channel == null ? NO_CHANNEL : channel);
        // 在此同步而不是只在一秒一次的那趟里同步：状态可能在任何 tick 翻成"电力不足"，
        // 而状态行会引用这个数字——陈旧的零会在真实数字到达前被打印最多一秒。
        int refused = this.tile.refusedCost();
        this.data.set(DATA_REFUSED_LO, refused & 0xFFFF);
        this.data.set(DATA_REFUSED_HI, (refused >>> 16) & 0xFFFF);
        long fuel = this.tile.fuelBuffer();
        for (int index = 0; index < 4; index++) {
            this.data.set(DATA_FUEL_0 + index,
                    (int) ((fuel >>> (16 * index)) & 0xFFFFL));
        }
        syncStructureProblem();
    }

    /** 把结构失败诊断拆成 16 位段镜像到客户端，包含预期方块的坐标与候选方块。 */
    private void syncStructureProblem() {
        assert this.tile != null;
        GPHostStructureProblem problem = this.tile.structureProblem();
        this.data.set(DATA_PROBLEM_KIND, problem.kind().ordinal());
        BlockPos pos = problem.pos();
        setSplit(DATA_PROBLEM_X_LO, DATA_PROBLEM_X_HI, pos == null ? 0 : pos.getX());
        setSplit(DATA_PROBLEM_Y_LO, DATA_PROBLEM_Y_HI, pos == null ? 0 : pos.getY());
        setSplit(DATA_PROBLEM_Z_LO, DATA_PROBLEM_Z_HI, pos == null ? 0 : pos.getZ());
        int blockId = problem.block() == null
                ? -1 : BuiltInRegistries.BLOCK.getId(problem.block());
        setSplit(DATA_PROBLEM_BLOCK_LO, DATA_PROBLEM_BLOCK_HI, blockId);
        this.data.set(DATA_PROBLEM_COUNT, problem.count() & 0xFFFF);
        this.data.set(DATA_PROBLEM_REQUIRED, problem.required() & 0xFFFF);
    }

    /** 把一个 int 拆成两个 16 位短值写入数据槽。 */
    private void setSplit(int lowIndex, int highIndex, int value) {
        this.data.set(lowIndex, value & 0xFFFF);
        this.data.set(highIndex, (value >>> 16) & 0xFFFF);
    }

    /** 侧栏显示的过超频设置；{@code -1} 表示自动。 */
    public int getOverclockLimit() {
        return this.data.get(DATA_OVERCLOCK);
    }

    /**
     * 实际生效的超频级数。
     *
     * <p>与 {@link #getOverclockLimit} 不同：设置可能是自动，而且无论如何能源端口都会钳制它。
     * 侧栏显示这一个，因为它是机器实际运行的级数，也是成本计费的依据。</p>
     */
    @SuppressWarnings("unused")
    public int getOverclockSteps() {
        return this.tile == null ? 0 : this.tile.effectiveOverclock();
    }

    /** 本机能源仓最多能支持的超频级数。 */
    public int getReachableOverclock() {
        return this.tile == null ? 0 : this.tile.reachableOverclock();
    }

    /** 超频输入框可以容纳的上限，与它编辑的设置无关。 */
    public int getOverclockCeiling() {
        return this.tile == null ? 0 : this.tile.overclockCeiling();
    }

    /**
     * 本机硬件给出的并行份数，不设上限时为 0。
     *
     * <p>直接读自方块实体，而不是在这里按电压等级重算：算术属于应用它的那台机器，
     * 在窗口里重复一份正是玩家看到的数字与调度器使用的数字开始分岔的原因。</p>
     */
    public int getMachineParallelCeiling() {
        return this.tile == null ? 0 : this.tile.machineParallelCeiling();
    }

    /** 上次搜索因成本拒绝的最便宜配方，单位 FE/t；没有时为 0。 */
    public int getRefusedCost() {
        return combine(DATA_REFUSED_LO, DATA_REFUSED_HI);
    }

    /** 侧栏显示的并行上限；{@code 0} 表示"总是最大"。 */
    public int getParallelLimit() {
        return this.data.get(DATA_PARALLEL);
    }

    /** 把当前机器状态写入同步的数据槽。 */
    private void syncData() {
        if (this.tile == null) {
            return;
        }
        int stored = this.tile.getStoredInputEnergy();
        int capacity = this.tile.getInputEnergyCapacity();
        int rate = this.tile.getInputEnergyRate();
        this.data.set(DATA_STORED_LO, stored & 0xFFFF);
        this.data.set(DATA_STORED_HI, (stored >>> 16) & 0xFFFF);
        this.data.set(DATA_CAPACITY_LO, capacity & 0xFFFF);
        this.data.set(DATA_CAPACITY_HI, (capacity >>> 16) & 0xFFFF);
        this.data.set(DATA_RATE_LO, rate & 0xFFFF);
        this.data.set(DATA_RATE_HI, (rate >>> 16) & 0xFFFF);
        this.data.set(DATA_FLAGS, this.tile.getStateFlags());
        this.data.set(DATA_OVERCLOCK, this.tile.getOverclockLimit());
        this.data.set(DATA_PARALLEL, this.tile.getParallelLimit());
        syncStatus();
    }

    /** 立即同步，然后重新开始一秒一次的节奏。 */
    public void forceSync() {
        if (this.tile == null) {
            return;
        }
        syncData();
        this.dataSyncCountdown = DATA_SYNC_INTERVAL_TICKS;
        super.broadcastChanges();
    }

    /**
     * Shift 点击的路由：机器槽是所有东西的第一目的地。
     *
     * <p>从机器槽 Shift 取出会把物品还给玩家。从玩家背包 Shift 时先试机器槽，
     * 失败再回退到在背包与快捷栏之间移动。</p>
     */
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;

        if (index == MACHINE_SLOT) {
            moved = this.moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
        } else {
            moved = this.moveItemStackTo(stack, MACHINE_SLOT, MACHINE_SLOT + 1, false);
            if (!moved) {
                moved = index < HOTBAR_START
                        ? this.moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)
                        : this.moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
            }
        }

        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        if (this.tile != null) {
            // 拆除按钮会移除主机，而被移除的方块实体仍保留其旧的世界与位置，
            // 因此这两项检查才是隔空关闭界面的东西。
            if (this.tile.isRemoved()) {
                return false;
            }
            // 检查主机方块类，而不是某台机器的 id：两个反应釜共用该类，
            // 若写基础 id 会让高级窗口在打开的同一 tick 就失效并被原版关掉。
            // 被拆除的主机会变成空气或机壳，都不属于该类，因此拆除情形仍会关闭窗口。
            if (this.tile.getLevel() != null
                    && !(this.tile.getLevel().getBlockState(this.tile.getBlockPos())
                            .getBlock() instanceof AbstractGPHostBlock)) {
                return false;
            }
        }
        return this.container.stillValid(player);
    }
}
