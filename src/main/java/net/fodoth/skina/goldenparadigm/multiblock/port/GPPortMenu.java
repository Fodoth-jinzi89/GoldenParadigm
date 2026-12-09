package net.fodoth.skina.goldenparadigm.multiblock.port;

import net.fodoth.skina.goldenparadigm.multiblock.api.PortEnergyTiers;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack;

/**
 * 本模组某个端口的容器。
 *
 * <p>窗口按 {@code gt_port_io.png} 布局，因此这里的每个坐标都取自那张图，而不是算出来的。这让窗口
 * 对所有端口种类都固定为同一尺寸：存储区是 3×3 网格，下半部分是玩家的，物品与流体完全相同，
 * 而能量端口沿用同一个框架，只在网格的位置换成一根进度条。</p>
 *
 * <p>只有玩家的槽位和两个单物品槽位是真正的容器槽位。端口自身的内容并不占槽位：窗口把它们列出来，
 * 并在两侧都从方块实体读取，因此它们完全不经过槽位同步。</p>
 */
public class GPPortMenu extends AbstractContainerMenu {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, GoldenParadigm.MODID);

    /** 位置、种类与槽位数：工厂所需的全部信息，由打开窗口的方块写入。 */
    public static final DeferredHolder<MenuType<?>, MenuType<GPPortMenu>> MENU =
            MENU_TYPES.register("gt_port", () -> IMenuTypeExtension.create(
                    (id, inventory, data) -> new GPPortMenu(id, inventory,
                            data.readBlockPos(), data.readEnum(PortKind.class),
                            data.readVarInt())));

    /** 同步值：端口装了多少、能装多少，以及它的输入速率。 */
    public static final int DATA_AMOUNT = 0;
    public static final int DATA_CAPACITY = 1;
    public static final int DATA_RATE = 2;
    /** 每个条目各占一格时为 1，可以跨占多格时为 0。 */
    public static final int DATA_SINGLE_CELL = 3;
    /** 端口还会穿透它的正面时为 1。 */
    public static final int DATA_ACTIVE = 4;
    /** 总成在其频道中算作能量输入舱室时为 1。 */
    public static final int DATA_ENERGY_CHANNEL = 5;
    private static final int DATA_COUNT = 6;

    /** 面板尺寸，取自图集。面板在图集条带开始处结束。 */
    public static final int IMAGE_WIDTH = 210;
    public static final int IMAGE_HEIGHT = 178;

    /**
     * 通用总成的同两个值，它的图集在下半区顶部多了一行槽体。
     *
     * <p>用第二对常量而不是共用一对：两张图是各自独立的文件，只有总成那张动过，所以把共用值平移
     * 十一个像素会让单种类窗口偏离它们自己的图。</p>
     */
    public static final int GENERAL_IMAGE_HEIGHT = 189;

    /** 槽位间距，与图集上的格子一致。 */
    public static final int SLOT_SIZE = 16;
    public static final int SLOT_STEP = 18;
    public static final int MAX_COLUMNS = 9;
    public static final int INVENTORY_ROWS = 3;

    /** 存储区：位于图集坐标上的 3×3 网格。 */
    public static final int STORAGE_X = 78;
    public static final int STORAGE_Y = 30;
    public static final int STORAGE_COLUMNS = 3;
    public static final int STORAGE_ROWS = 3;
    public static final int STORAGE_CELLS = STORAGE_COLUMNS * STORAGE_ROWS;

    /**
     * 玩家物品栏的原点，取自图集。
     *
     * <p>向菜单询问而不是直接读常量：总成的图集在下半区顶部多了一行槽体，那一区里的所有东西都随之下移
     * 十一个像素。上面那三块开关面板位于面板本体上，因此没有移动。</p>
     */
    public static final int INVENTORY_X = 9;
    public static final int INVENTORY_Y = 95;
    public static final int HOTBAR_Y = 153;

    /** 总成的同样三个值，低十一个像素。 */
    private static final int GENERAL_SHIFT = 11;

    /** 本窗口的下半区比单种类图集低多少。 */
    private int bandShift() {
        return this.kind == PortKind.GENERAL ? GENERAL_SHIFT : 0;
    }

    /** 右侧的两个单物品槽位：上面是工具，下面是过滤。 */
    public static final int TOOL_X = 180;
    public static final int TOOL_Y = 115;
    public static final int FILTER_X = 180;
    public static final int FILTER_Y = 146;

    /** 工具槽位、然后是过滤槽位在本菜单槽位列表头部的位置。 */
    public static final int TOOL_INDEX = 0;
    public static final int FILTER_INDEX = 1;
    private static final int OWN_SLOTS = 2;

    private final GPPortBlockEntity port;
    private final boolean clientSide;
    private final PortKind kind;
    private final ContainerData data;

    public GPPortMenu(int id, Inventory inventory, BlockPos pos,
                      PortKind kind, int slots) {
        super(MENU.get(), id);
        this.port = resolve(inventory, pos);
        this.clientSide = inventory.player.level().isClientSide;
        this.kind = this.port != null ? this.port.kind() : kind;

        this.data = new SyncedData();
        addDataSlots(this.data);

        // 工具与过滤槽位排在前面，这样无论玩家的槽位数是多少，它们的下标都固定不变。
        int shift = bandShift();
        addSlot(new SlotItemHandler(ownHandler(this.port, true), 0, TOOL_X, TOOL_Y + shift));
        addSlot(new SlotItemHandler(ownHandler(this.port, false), 0, FILTER_X, FILTER_Y + shift));

        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int column = 0; column < MAX_COLUMNS; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9,
                        INVENTORY_X + column * SLOT_STEP, INVENTORY_Y + shift + row * SLOT_STEP));
            }
        }
        for (int column = 0; column < MAX_COLUMNS; column++) {
            addSlot(new Slot(inventory, column,
                    INVENTORY_X + column * SLOT_STEP, HOTBAR_Y + shift));
        }
    }

    /**
     * 工具或过滤槽位背后的 handler。
     *
     * <p>客户端菜单没有方块实体可读，但 {@code SlotItemHandler} 仍然需要一个地方来放同步过来的堆叠。
     * 那里用一个单槽 handler 顶替；它的内容随服务端的数值到达而被替换，从不写到任何地方。</p>
     */
    private static IItemHandler ownHandler(GPPortBlockEntity port, boolean tool) {
        if (port != null) {
            return tool ? port.toolSlot() : port.filterSlot();
        }
        return tool ? CLIENT_TOOL : CLIENT_FILTER;
    }

    /** 客户端的替身，每个槽位一个，这样两者不会互相覆盖。 */
    private static final ItemStackHandler CLIENT_TOOL = new ItemStackHandler(1);
    private static final ItemStackHandler CLIENT_FILTER = new ItemStackHandler(1);

    /**
     * 菜单的跟踪数值。
     *
     * <p>只有服务端从实体作答。客户端那份实体副本不能用于此——它只会被告知物品堆叠和字段文本，
     * 从不涉及流体或能量数量——所以服务端的数字由 {@link #set} 写入缓存，再由 {@link #get} 读回。</p>
     */
    private final class SyncedData implements ContainerData {

        private final int[] cache = new int[DATA_COUNT];

        @Override
        public int get(int index) {
            if (!GPPortMenu.this.clientSide) {
                return switch (index) {
                    case DATA_AMOUNT -> GPPortMenu.this.filled();
                    case DATA_CAPACITY -> GPPortMenu.this.capacity();
                    case DATA_RATE -> GPPortMenu.this.inputRate();
                case DATA_SINGLE_CELL -> GPPortMenu.this.isSingleCellMode() ? 1 : 0;
                case DATA_ACTIVE -> GPPortMenu.this.isActivePort() ? 1 : 0;
                case DATA_ENERGY_CHANNEL -> GPPortMenu.this.portJoinsEnergyChannel() ? 1 : 0;
                    default -> 0;
                };
            }
            return this.cache[index];
        }

        @Override
        public void set(int index, int value) {
            this.cache[index] = value;
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }

    /** 在服务端解析方块实体；客户端返回 {@code null}。 */
    private static GPPortBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof GPPortBlockEntity found) {
            return found;
        }
        return null;
    }

    public PortKind kind() {
        return this.kind;
    }

    /**
     * 这个端口朝哪个方向。
     *
     * <p>两侧都从实体读取：与数量不同，方向由放置的方块固定下来，所以客户端副本携带的信息
     * 与服务端一样可靠。</p>
     */
    public PortMode mode() {
        return this.port == null ? PortMode.INPUT : this.port.mode();
    }

    /** 本窗口背后的方块实体，客户端为 {@code null}。 */
    public GPPortBlockEntity port() {
        return this.port;
    }

    /** {@code mode} 字段当前的文本，没有实体时取默认值。 */
    public String modeText() {
        return this.port == null ? GPPortBlockEntity.DEFAULT_TEXT : this.port.modeText();
    }

    /** {@code channel} 字段当前的文本。 */
    public String channelText() {
        return this.port == null ? GPPortBlockEntity.DEFAULT_TEXT : this.port.channelText();
    }

    /** {@code priority} 字段当前的文本。 */
    public String priorityText() {
        return this.port == null ? GPPortBlockEntity.DEFAULT_TEXT : this.port.priorityText();
    }

    /** 端口当前持有的内容，以窗口所列的反应堆叠表示。 */
    public List<GPReactionStack> contents() {
        return this.port == null ? List.of() : this.port.contents();
    }

    /**
     * 存了多少。
     *
     * <p>能量端口给出以 FE 计的电荷，流体端口给出以 mB 计的罐内量；两者都是实体已经在追踪的单一数量。
     * 物品则对条目求和，因为物品端口的内容是一组堆叠，而不是一个数量。</p>
     */
    public int filled() {
        if (this.port == null) {
            return 0;
        }
        if (this.kind == PortKind.ENERGY) {
            var storage = this.port.energyStorage();
            return storage == null ? 0 : storage.getEnergyStored();
        }
        long total = 0L;
        for (GPReactionStack stack : this.port.contents()) {
            total += stack.amount();
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /** 端口能装多少，单位与 {@link #filled()} 相同。 */
    public int capacity() {
        return this.port == null ? 0 : this.port.capacity();
    }

    /** 同步过来的存储量。 */
    public int syncedAmount() {
        return this.data.get(DATA_AMOUNT);
    }

    /** 同步过来的容量。 */
    public int syncedCapacity() {
        return this.data.get(DATA_CAPACITY);
    }

    /** 单个格子能装多少，条目的跨格数正是以此衡量。 */
    public int slotLimit() {
        return this.port == null ? 64 : this.port.cellSize();
    }

    /** 每个条目是否只占一个格子。 */
    public boolean isSingleCellMode() {
        return this.port == null || this.port.isSingleCellMode();
    }

    /** 端口是否还会穿透它的正面，而不只是等着被别人访问。 */
    public boolean isActivePort() {
        return this.port == null || this.port.isActive();
    }

    /**
     * 总成在其频道中是否算作能量输入舱室。
     *
     * <p>经过同步而不是直接从实体读取：按钮必须在两侧都显示服务端的答案，而客户端那份实体副本
     * 并不是机器所咨询的那一份。</p>
     */
    public boolean joinsEnergyChannel() {
        return this.data.get(DATA_ENERGY_CHANNEL) != 0;
    }

    /**
     * 同一个问题，但向服务端的实体询问。
     *
     * <p>与 {@link #joinsEnergyChannel()} 分开，因为后者读的是同步槽位，而那个槽位的填充正是靠询问
     * 这个方法。在 {@link SyncedData#get} 里使用它会回调到它正在计算的那个槽位，并一直递归到栈耗尽——
     * 这就是按下按钮会崩溃、而不只是显示错状态的原因。</p>
     */
    private boolean portJoinsEnergyChannel() {
        return this.port == null || this.port.joinsEnergyChannel();
    }

    /** 同步过来的输入速率，单位 FE/t。 */
    public int syncedRate() {
        return this.data.get(DATA_RATE);
    }

    /**
     * 供槽体使用的电荷与上限，单位 FE。
     *
     * <p>单独提供访问器，而不是用 {@link #syncedAmount()} 与 {@link #syncedCapacity()}：在总成上，
     * 那两个返回的是字节，因为它的存储以字节计。槽体是同一窗口中的能量半边，必须用 FE 告知，
     * 所以它单独询问，而不是被塞进一个单位错误数字。</p>
     */
    public int energyStored() {
        var storage = this.port == null ? null : this.port.energyStorage();
        return storage == null ? 0 : storage.getEnergyStored();
    }

    /** 同一个上限，单位 FE。 */
    public int energyCapacity() {
        var storage = this.port == null ? null : this.port.energyStorage();
        if (storage != null) {
            return storage.getMaxEnergyStored();
        }
        // 跟随等级与方向，两者都由放置的方块固定下来。因此实体尚未同步的窗口仍能画出
        // 尺寸正确的槽体，而不是一个空槽体。
        int level = this.port == null ? 1 : this.port.portTier().level();
        return this.mode() == PortMode.OUTPUT
                ? PortEnergyTiers.outputCapacity(level)
                : PortEnergyTiers.capacity(level);
    }

    /** 端口接收能量的快慢，单位 FE/t。 */
    public int inputRate() {
        return this.port == null ? 0 : this.port.inputRate();
    }

    /** 存储区显示多少个堆叠格子。能量端口不显示格子。 */
    public int visibleCells() {
        return this.kind == PortKind.ENERGY ? 0 : STORAGE_CELLS;
    }

    /** 端口当前装了多少种。 */
    public int usedCells() {
        return contents().size();
    }

    /**
     * 通用总成持有多少字节，精确值。
     *
     * <p>不同步：上限跟随等级，等级跟随方块，所以两侧都从同一处读取。只有已存数字需要传输，
     * 而它在总成快满之前都小到能放进一个同步 int。</p>
     */
    public long generalBytes() {
        return this.port == null ? 0L : this.port.generalBytes();
    }

    /** 通用总成持有多少种不同的东西，精确值。 */
    public int generalTypes() {
        return this.port == null ? 0 : this.port.generalTypes();
    }

    /** 总成当前持有的字节数，为五种之和。 */
    public long generalBytesUsed() {
        return this.port == null ? 0L : this.port.generalBytesUsed();
    }

    /** 总成当前持有的种类数。 */
    public int generalTypesUsed() {
        return this.port == null ? 0 : this.port.generalTypesUsed();
    }

    /**
     * 端口总共有多少格子，即其等级对应的槽位数。
     *
     * <p>不是可见区域的大小：那块区域是固定的 3×3 窗口，在端口持有的内容里翻页，所以报出它的九
     * 会让每个等级都显示“9”，恰好藏起读数存在的意义。</p>
     */
    public int totalCells() {
        return switch (this.kind) {
            case ITEM -> this.port == null ? 0 : this.port.itemHandler() == null
                    ? 0 : Objects.requireNonNull(this.port.itemHandler()).getSlots();
            case FLUID -> this.port == null ? 0 : this.port.fluidHandler() == null
                    ? 0 : Objects.requireNonNull(this.port.fluidHandler()).getTanks();
            case ENERGY -> 0;
            case CHEMICAL -> this.port == null ? 0 : this.port.chemicalTankCount();
            case ESSENTIA -> this.port == null ? 0 : this.port.essentiaTankCount();
            // 总成改为报告字节与种类，而不是格子数；参见 #generalBytes。
            case GENERAL -> 0;
        };
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return this.port != null && this.port.getLevel() != null
                && player.distanceToSqr(
                        this.port.getBlockPos().getX() + 0.5D,
                        this.port.getBlockPos().getY() + 0.5D,
                        this.port.getBlockPos().getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int playerStart = OWN_SLOTS;
        int playerEnd = this.slots.size();
        int gridEnd = playerStart + INVENTORY_ROWS * MAX_COLUMNS;

        if (index < OWN_SLOTS) {
            // 从工具或过滤槽位取出，只放进玩家的物品栏。
            if (!moveItemStackTo(stack, playerStart, playerEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (index < gridEnd) {
            if (!moveItemStackTo(stack, gridEnd, playerEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, playerStart, gridEnd, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }
}
