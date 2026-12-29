package net.fodoth.skina.goldenparadigm.api.multiblock.host;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;


import net.fodoth.skina.goldenparadigm.api.multiblock.port.*;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructure;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureCandidates;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.MenuProvider;
import net.fodoth.skina.goldenparadigm.api.util.GPColorTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeRoll;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeMatcher;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;

import java.math.BigInteger;

import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Nameable;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPMatchedRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeInput;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.impl.common.host.GPAccidentNoticeStore;
import net.fodoth.skina.goldenparadigm.util.GPItemPickupUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.MenuType;

/**
 * 多方块机器的通用模板：结构扫描与层级、端口绑定、配方搜索、并行/批次/超频、能量结算、
 * 产物投递、拆除与存档。
 *
 * <p>具体机器只需回答结构名、机壳、名称键、窗口类型与配方集；其余逻辑都由这里驱动。</p>
 */
public abstract class AbstractGPHostBE extends BlockEntity
        implements MenuProvider, Nameable, WorldlyContainer {
    @Nullable
    protected GPStructure structure;
    @Nullable
    protected GPMatchedRecipe activeRecipe;
    protected int progress;
    protected int maxProgress;
    protected int patternVersion;
    protected int structureCheckTick;
    protected int lastRecipeSearchVersion = -1;
    protected int lastInputSignature = Integer.MIN_VALUE;

    private int scanCountdown = 1;

    private static final String TAG_CUSTOM_NAME = "CustomName";
    private static final String TAG_PLACER = "Placer";
    @Nullable
    protected Component customName;
    @Nullable
    private UUID placerUuid;

    /**
     * 控制器槽：GUI 里唯一一个真实容器槽，拆除时随机器一起归还。
     */
    protected final ItemStackHandler controllerSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    };

    public abstract String getMachineId();

    /**
     * 结构文件的基础名；层级 > 1 时追加 {@code _t<层级>}。
     */
    protected abstract String structureName();

    /**
     * 结构自检间隔的保守默认值（tick）。
     */
    protected static final int DEFAULT_STRUCTURE_SCAN_INTERVAL_TICKS = 200;

    /**
     * 空闲机器寻找配方的间隔默认值（tick）。
     */
    protected static final int DEFAULT_RECIPE_SEARCH_INTERVAL_TICKS = 20;

    /**
     * 批次模式把短配方拉长到的最小时长默认值（tick）。
     */
    protected static final int DEFAULT_BATCH_MIN_TICKS = 128;

    /**
     * 结构自检间隔（tick），默认 {@value #DEFAULT_STRUCTURE_SCAN_INTERVAL_TICKS}。
     *
     * <p>做成钩子是因为间隔应当可配置，而配置属于实现层：api 只给一个保守的默认值，
     * 需要跟随玩家设置的机器覆盖这里去读自己的配置。</p>
     */
    protected int structureScanIntervalTicks() {
        return DEFAULT_STRUCTURE_SCAN_INTERVAL_TICKS;
    }

    /**
     * 空闲机器寻找配方的间隔（tick），默认 {@value #DEFAULT_RECIPE_SEARCH_INTERVAL_TICKS}。
     *
     * <p>同 {@link #structureScanIntervalTicks()}：api 不认识配置，实现方覆盖它去读配置。</p>
     */
    protected int recipeSearchIntervalTicks() {
        return DEFAULT_RECIPE_SEARCH_INTERVAL_TICKS;
    }

    /**
     * 批次模式下一次运行至少要凑到多少 tick，默认 {@value #DEFAULT_BATCH_MIN_TICKS}。
     *
     * <p>同 {@link #structureScanIntervalTicks()}：由实现方决定是否跟随配置。</p>
     */
    protected int batchMinTicks() {
        return DEFAULT_BATCH_MIN_TICKS;
    }

    /**
     * 批量运行份数超过多少后，概率条目改按期望值结算。
     *
     * <p>默认 {@link GPRecipeRoll#EXACT_ROLL_LIMIT}；同 {@link #structureScanIntervalTicks()}，
     * 由实现方覆盖以跟随配置。</p>
     */
    protected int batchExpectationThreshold() {
        return GPRecipeRoll.EXACT_ROLL_LIMIT;
    }

    /**
     * 未指定时主机建造的层级。
     *
     * <p>也是新放置的主机起始的层级，所以未被动过的机器与层级功能出现之前完全一致。</p>
     */
    public static final int DEFAULT_STRUCTURE_TIER = 1;

    /**
     * 形状可用的最高层级。设上限是因为投影器按手持数量推导层级，
     * 一叠 64 个不能变成 64 种不同结构。
     */
    public static final int MAX_STRUCTURE_TIER = 2;

    /**
     * 控制器槽等同普通存储槽，因此可以叠满一整叠。
     */
    public static final int CONTROLLER_SLOT_LIMIT = 64;

    /**
     * 机器上次自行停机的原因。
     *
     * <p>与 {@link #running} 分开存放："关"本身分不清是玩家按了按钮还是跳了闸，
     * 而界面状态行必须能区分二者。重新启动时复位，所以它总描述最近一次停机。</p>
     */
    private GPHostStatus stopReason = GPHostStatus.OFF;

    /**
     * 本主机装配的层级形状。
     *
     * <p>有意放在实体上而不是做成方块状态属性：方块状态已有六位（facing、mirrored、running、
     * crafting、roll、formed），每一位都成倍放大变体数量，再加第七位会让 384 个文件的模型翻倍，
     * 而这个值在渲染方块本身时从不需要读取。</p>
     *
     * <p>玩家选择层级时由投影器写入，之后每一步——形状匹配、建造流程、面板读数——都从这里读回，
     * 因此只有一个答案，而不是两处各自协商的值。</p>
     */
    private int structureTier = DEFAULT_STRUCTURE_TIER;

    /**
     * 从磁盘读回、等待形状重新解析的合成。
     *
     * <p>{@code loadAdditional} 执行时世界还不足以向配方管理器查询配方，因此这里先把 id 存下，
     * 等第一个有结构的 tick 再取用。存 id 而不存对象，是因为数据包可能在世界关闭期间删除了该配方，
     * 那时必须是"没有可恢复的东西"，而不是沿用旧匹配。</p>
     */
    @Nullable
    private ResourceLocation pendingRecipe;
    private int pendingProgress;
    private int pendingLength;
    /**
     * 存档中的合成运行的份数，读回后让恢复的合成保留其并行账单。
     */
    private int pendingCopies = 1;
    /**
     * 存档中合成的抽取结果，暂存到配方重新解析为止。
     */
    @Nullable
    private List<GPRecipeStack> pendingRolledInputs;
    @Nullable
    private List<GPRecipeStack> pendingRolledOutputs;
    /**
     * 存档中的抽取是否按期望值结算，与之一同暂存。
     */
    private boolean pendingRolledByExpectation;
    /**
     * 暂存合成所属的组；存档未指明时为不受限。
     */
    @Nullable
    private Integer pendingChannel;
    @Nullable
    private Integer pendingMode;

    /**
     * 刚载入的机器等待的 tick 数，期间基础 tick 不得启动任何工作。
     *
     * <p>与恢复不同：这里防的是<em>新的</em>合成。区块比邻居先回来，载入后的最初时刻机器看上去
     * 已装配，但端口可能还没读到。此时匹配会取用真实内容根本付不起的材料。</p>
     */
    private int settleTicks;

    /**
     * 已多少次查找存档合成仍未找到。
     *
     * <p>冷启动时载入在配方管理器同步之前就返回实体，因此最初几次查不到是正常的。计次而不是无限重试，
     * 因为真正被删掉的配方必须停止询问。</p>
     */
    private int resumeAttempts;

    /**
     * 正在进行的反应的产物，供界面读取。
     *
     * <p>不持久化：它描述飞行中的合成，重载后由输入重建。陈旧的列表会让界面为一个并未进行的反应
     * 报出产物。</p>
     */
    private List<GPRecipeStack> activeProducts = List.of();

    /**
     * 正在进行的合成的时长，用于把每份用量换算成速率。
     */
    private int activeProcessingTime;

    /**
     * 产能机器当前的热值缓存（FE）。
     *
     * <p>与 {@link #activeRecipe} 一起跨结构失效保留；主机被拆除时才清空。</p>
     */
    private long fuelBuffer;
    /** 当前燃料周期开始时的热值总量（含为补足 1 秒窗口而燃烧的多份燃料与结转缓存）。 */
    private long fuelBufferTotalValue;

    /**
     * 产能机器是否因动力仓装不下 1 tick 输出而暂停。
     */
    private boolean fuelPaused;

    /**
     * 暂停期间距离下一次检查动力仓空间的 tick 数。
     */
    private int fuelPauseCheckCooldown;

    /**
     * 产能机器在搜索下一份燃料时是否放宽「能装下整 tick 输出」的条件。
     *
     * <p>仅在同一 tick 内把旧燃料缓存转存后立即衔接下一份时置位：此时剩下的空间正好对应
     * 这一 tick 尚未补足的预算，不能按完整 1t 重新要求。</p>
     */
    private boolean generatorAllowPartialRoom;

    /**
     * 本次运行实际消耗的输入，在开始时抽取一次。
     *
     * <p>整个合成期间保留而不重新抽取，使取用的数量与运行决定的一致：抽取覆盖所有份数，
     * 若在消耗时再抽一次会取到另一组。非本模组配方或尚未掷点时为 {@code null}，意为按完整列表处理；
     * 空列表则表示一个条目都没幸存。</p>
     */
    @Nullable
    private List<GPRecipeStack> rolledInputs;

    /**
     * 本次运行实际产出的输出，与 {@link #rolledInputs} 同一时刻抽取。
     *
     * <p>结束时交付，中途镜像给界面，因此旁观合成的玩家看到的是真正会交出的东西，
     * 而不是配方可能产出的一切。</p>
     */
    @Nullable
    private List<GPRecipeStack> rolledOutputs;

    /**
     * 本次运行的抽取是否按期望值结算而非随机抽取。
     *
     * <p>已结算的抽取把份数折进了用量里，运行不得再缩放一次——置位时 {@link #copiesOf} 返回 1。
     * 用标志而不是从用量推断，因为两种模式产生的列表无法区分，而恢复的合成必须知道自己属于哪种。</p>
     */
    private boolean rolledByExpectation;
    private static final String TAG_CONTROLLER = "Controller";
    private static final String TAG_LOCK_RECIPE = "LockRecipe";
    private static final String TAG_LOCKED_RECIPE = "LockedRecipe";
    private static final String TAG_VOID_OUTPUT = "VoidOutput";
    private static final String TAG_BATCH_MODE = "BatchMode";
    private static final String TAG_ISOLATE_INPUT = "IsolateInput";
    private static final String TAG_RUNNING = "Running";
    /**
     * 飞行中的合成，因此中途退出世界不会吞掉其输入。
     */
    private static final String TAG_ACTIVE_RECIPE = "ActiveRecipe";
    private static final String TAG_ACTIVE_PROGRESS = "ActiveProgress";
    private static final String TAG_ACTIVE_LENGTH = "ActiveLength";
    private static final String TAG_ACTIVE_OVERCLOCK = "ActiveOverclock";
    /**
     * 存档合成运行的份数；没有它恢复的合成只会按单份计费。
     */
    private static final String TAG_ACTIVE_COPIES = "ActiveCopies";
    /**
     * 决定本次合成输入与产出的抽取，使重载不再重抽。
     */
    private static final String TAG_ROLLED_INPUTS = "RolledInputs";
    private static final String TAG_ROLLED_OUTPUTS = "RolledOutputs";
    /**
     * 存档的抽取是否按期望值结算，因此其中已含份数。
     */
    private static final String TAG_ROLLED_BY_EXPECTATION = "RolledByExpectation";
    /**
     * 合成匹配时所属的组，使其持续从该组取用并向该组交付。
     */
    private static final String TAG_ACTIVE_CHANNEL = "ActiveChannel";
    private static final String TAG_ACTIVE_MODE = "ActiveMode";
    /**
     * 本机最多可超频多少；见 {@link #NO_OVERCLOCK_LIMIT}。
     */
    private static final String TAG_OVERCLOCK_LIMIT = "OverclockLimit";
    /**
     * 并行上限；见 {@link #ALWAYS_MAX_PARALLEL}。
     */
    private static final String TAG_PARALLEL_LIMIT = "ParallelLimit";
    /**
     * 本主机正在建造的层级形状；缺省表示 {@link #DEFAULT_STRUCTURE_TIER}。
     */
    private static final String TAG_STRUCTURE_TIER = "StructureTier";
    private static final String TAG_FUEL_BUFFER = "FuelBuffer";
    private static final String TAG_FUEL_BUFFER_TOTAL = "FuelBufferTotal";
    private static final String TAG_FUEL_PAUSED = "FuelPaused";
    private static final int FUEL_PAUSE_CHECK_TICKS = 20;

    /*
      从 1 开始，使第一个服务器 tick 就做一次检查。

      <p>这样同时覆盖"刚放下机器"与"区块重载"：两种情况方块都应立即确定装配状态，
      而不是再显示十秒未装配的贴图。</p>
     */

    /**
     * 空闲找配方的冷却；连续合成时由完成后的直通路径绕过。
     */
    private int recipeSearchCooldown;

    /**
     * 结构线圈当前是否点亮，首次同步前为 {@code null}。
     *
     * <p>缓存起来以便只在结果变化时遍历结构；初值为 null 会在区块重载后强制走一遍，
     * 因为此时主机自己的方块状态是从磁盘恢复的，看起来毫无变化。</p>
     */
    @Nullable
    private Boolean coilLight;

    /**
     * 最近一次结构检查的具体失败原因，供界面状态行解释为什么结构不完整。
     *
     * <p>只保存在服务端并由菜单数据槽镜像到客户端；成型成功时清空，扫描或手动成型失败时刷新。</p>
     */
    private GPHostStructureProblem structureProblem = GPHostStructureProblem.NONE;

    private boolean lockRecipe;

    /**
     * {@link #lockRecipe} 把机器锁定到的那条反应的 id。
     *
     * <p>按 id 而非对象保存：配方会因数据包变化而重载，陈旧的实例会悄悄停止匹配。
     * id 能跨重载存活，配方被移除时只是解析不到，读作"锁定到了一个已不存在的东西"。</p>
     */
    @Nullable
    private ResourceLocation lockedRecipeId;
    private boolean voidOutput;
    private boolean batchMode = true;

    /**
     * "输入隔离"开关，默认打开。
     *
     * <p>隔离意味着每个端口只对自己声明的频道负责，这正是让一台机器承载多条独立产线的机制。
     * 关闭后机器忽略每个端口的频道字段，把它们都当作频道 {@code 0}，整个结构表现为一条线——
     * 当布局使用了配方并不区分的频道时很有用。</p>
     *
     * <p>默认打开，因为无频道布局原本就是这个行为：每个端口默认频道 0，于是全部并在一起。</p>
     */
    private boolean isolateInput = true;

    /**
     * 正在进行的合成所属的频道组，空闲时为 {@code null}。
     *
     * <p>配方开始时锁定并保持到结束，因此产物回到供给输入的组，能量也全程取自同一组。
     * 合成过程中玩家无法改频道，因为机器繁忙时窗口拒绝编辑；即使端口被以别的方式重排，
     * 这个字段也让产物落在输入来源处。</p>
     */
    @Nullable
    private Integer activeChannel;

    /**
     * 正在尝试的模式，没有模式生效时为 {@code null}。
     *
     * <p>搜索期间与 {@link #selectedChannel} 一同设置，合成开始时一同固定，
     * 使本次运行持续匹配它开始时的模式。</p>
     */
    @Nullable
    private Integer selectedMode;

    /**
     * 为正在进行的合成固定的模式；没有时为 {@code null}。
     */
    @Nullable
    private Integer activeMode;

    /**
     * 本次合成使用的超频级数，在开始时固定。
     *
     * <p>固定而不实时读取：上限来自能源端口，玩家在合成中途加装端口不得改变飞行中运行的耗电。</p>
     */
    private int activeOverclock;

    /**
     * 本次合成运行多少份配方，即并行乘以批次。
     *
     * <p>记录下来而非事后推导：要素与化学品的用量不属于匹配的物品/流体列表，
     * 从那些列表反推倍数只在配方有物品产出时才成立。保留这个数字让纯类型配方与物品配方一样缩放。</p>
     *
     * <p>不持久化：它描述飞行中的合成，重载后会重建。</p>
     */
    private int runCopies = 1;

    /**
     * 正在进行的合成每 tick 的精确账单，未计超频。
     *
     * <p>用 {@code BigInteger} 是因为大倍数与昂贵配方的乘积没有理由塞进 {@code int}——
     * 在此处饱和会让巨型机器表现得像只是"较大"的机器。只有到达 FE API 时才饱和。</p>
     */
    private BigInteger runCost = BigInteger.ZERO;

    /**
     * 可使用的端口所属的频道组，所有端口都允许时为 {@code null}。
     *
     * <p>每次端口查询——输入处理器、输出端口、能源——都经此过滤，因此尝试某组时，
     * 其他频道的端口对机器不可见。空闲时为 {@code null}，整台机器可见，
     * 也是窗口在无合成可报告时显示的状态。</p>
     */
    @Nullable
    private Integer selectedChannel;

    /**
     * 上一 tick 时所有端口的频道文本，用于察觉编辑。
     */
    private String lastChannelSignature = "";

    /**
     * 同优先级端口之间打破平局的洗牌源。
     *
     * <p>合成开始时重新播种，因此顺序在本次合成期间固定——取用的输入和交付的端口保持一致——
     * 但不同合成之间不同，这使某个端口不会总被第一个抽干。</p>
     */
    private Random portShuffle = new Random();

    /**
     * 生效组的端口，按当前合成固定的顺序排列。
     */
    @Nullable
    private List<GPPortBinding> cachedPorts;

    /**
     * 该缓存顺序对应的组。
     */
    @Nullable
    private Integer cachedPortGroup;

    /**
     * 每次丢弃缓存顺序时递增，使过期的组检查无法复用它。
     */
    private int portGeneration;

    /**
     * 缓存顺序建立时的 {@link #portGeneration} 值。
     */
    private int portGenerationCache = -1;

    /**
     * 本机可运行的频道，按尝试顺序排列。
     *
     * <p>由每个端口的频道字段汇集：每个具名频道贡献一组，各组升序排列，通配组排在最后。
     * 通配组排最后是因为只由通配端口组成的组是其他所有组的子集——别人匹配失败的配方它也匹配不上——
     * 但仍要尝试，因为端口全为通配的机器只有这一组。</p>
     *
     * <p>重复的组会被丢弃：两个频道若恰好选中同一批端口，否则各自都要付一次完整搜索的代价。</p>
     */
    private List<Integer> channelGroups() {
        if (this.structure == null) {
            return List.of(GPPortChannels.WILDCARD);
        }
        if (!this.isolateInput) {
            // 关闭隔离：忽略端口的频道字段，于是只有一组可试——通配组——所有端口都归入其中。
            // 再去搜索已声明的频道，只会对同一批端口重复同一次匹配。
            return List.of(GPPortChannels.WILDCARD);
        }
        TreeSet<Integer> seen = new TreeSet<>();
        boolean anyWildcard = false;
        for (GPPortBinding port : this.structure.getPorts()) {
            // 耗能机器跳过动力仓：它属于频道 3 时会在列表上放出一个里面什么都没有的组 3。
            // 发电机则相反，动力仓是它唯一的能量出口，其频道必须参与统一分组。
            if (isDynamo(port) && !isGenerator()) {
                continue;
            }
            for (int channel : channelsOf(port)) {
                if (channel == GPPortChannels.WILDCARD) {
                    anyWildcard = true;
                } else {
                    seen.add(channel);
                }
            }
        }
        List<Integer> groups = new ArrayList<>(seen);
        if (anyWildcard) {
            groups.add(GPPortChannels.WILDCARD);
        }
        if (groups.isEmpty()) {
            groups.add(GPPortChannels.WILDCARD);
        }
        return dropDuplicateGroups(groups);
    }

    /**
     * 要尝试的模式，按尝试顺序排列。
     *
     * <p>由当前组的端口推导，按端口自身使用的同一优先级排序。端口的模式字段列出它服务的模式，
     * {@code 0} 是通配：这样的端口服务所有模式，因此不贡献自己的条目。</p>
     *
     * <p>所以端口排序为 {@code -2, 3, 4, 21, 1, 0} 的组给出模式顺序 {@code -2, 3, 4, 21, 1}
     * ——通配端口不为列表添加任何东西。通配模式仍追加在最后，使全通配端口的组也有一个模式可跑。</p>
     */
    private List<Integer> modeOrder() {
        if (this.structure == null) {
            return List.of(GPPortChannels.WILDCARD);
        }

        // 按优先级顺序遍历端口，使模式与端口得到同样的排序。
        // 每个条目只添加一次，按首次出现顺序：多个端口声明的模式属于它们全部，只需尝试一次。
        LinkedHashSet<Integer> ordered = new LinkedHashSet<>();
        @SuppressWarnings("unused") boolean anyWildcardPort = false;
        for (GPPortBinding port : sortedPorts()) {
            List<Integer> modes = modesOf(port);
            if (modes.contains(GPPortChannels.WILDCARD)) {
                //noinspection UnusedAssignment
                anyWildcardPort = true;
                continue;
            }
            ordered.addAll(modes);
        }

        List<Integer> modes = new ArrayList<>(ordered);
        // 通配模式排最后，理由同通配频道：它能匹配其他所有模式已经试过的东西，
        // 所以它是兜底而非首选。
        modes.add(GPPortChannels.WILDCARD);
        return modes;
    }

    /**
     * 绑定端口声明的模式，直接从端口自己的方块实体读取。
     */
    private List<Integer> modesOf(GPPortBinding port) {
        if (this.level != null
                && this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
            return entity.modes();
        }
        return List.of(GPPortChannels.WILDCARD);
    }

    /**
     * 某个端口自己声明的通道，直接从端口方块实体读取。
     *
     * <p>绑定只记录位置、种类与方向，通道字段在本模组的端口实体上；
     * 不是本模组端口的方块没有通道字段，按通配处理。</p>
     */
    private List<Integer> channelsOf(GPPortBinding port) {
        if (this.level != null
                && this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
            return entity.channels();
        }
        return List.of(GPPortChannels.WILDCARD);
    }

    /**
     * 丢弃与更早的组选中完全相同端口的组。
     *
     * <p>当一组端口也全在另一组里时，两个频道会指向同一批端口，这在通配端口很多的布局中很常见。
     * 对同一批端口匹配两次配方，只会重复一次已经失败的搜索。</p>
     */
    private List<Integer> dropDuplicateGroups(List<Integer> groups) {
        List<Integer> kept = new ArrayList<>();
        Set<String> signatures = new HashSet<>();
        for (int group : groups) {
            if (signatures.add(portSignatureFor(group))) {
                kept.add(group);
            }
        }
        return kept;
    }

    /**
     * 某个频道组会选中哪些端口的稳定描述。
     */
    private String portSignatureFor(int channel) {
        StringBuilder out = new StringBuilder();
        if (this.structure != null) {
            for (GPPortBinding port : this.structure.getPorts()) {
                // 发电机的动力仓也是分组的一员：它属于哪一组决定该组能否输出能量，
                // 因此签名必须把它算进去，否则两个成员不同的组会被误判为重复而丢弃。
                if ((!isDynamo(port) || isGenerator()) && portJoins(port, channel)) {
                    out.append(port.pos().asLong()).append(';');
                }
            }
        }
        return out.toString();
    }

    /**
     * 端口是否是发电机仓——形状允许但本机从不使用的一类部件。
     *
     * <p>只有能源<em>输入</em>仓为反应供电。发电机仍可放置，因为图案的 {@code any} 单元接受它，
     * 但它不属于本机：既不供电也不接收产物，而且不得自成一个频道组。
     * 所有端口查询都从这里开始，因此一个判定覆盖全部。</p>
     */
    private static boolean isDynamo(GPPortBinding port) {
        return port.kind() == GPPortKind.ENERGY && !port.isInput();
    }

    /**
     * 端口是否属于 {@code channel} 的组。{@code null} 频道表示"全部"。
     *
     * <p>这是唯一判定端口归属的地方，因此"输入隔离"开关只在此处生效，别无他处：
     * 一个答案同时覆盖配方搜索、运行中合成的取电与产物交付。</p>
     */
    private boolean portJoins(GPPortBinding port, @Nullable Integer channel) {
        if (channel == null) {
            return true;
        }
        if (!this.isolateInput) {
            // 关闭隔离：每个端口都当作频道字段为 0，于是整台机器表现为一组，
            // 端口自己的频道设置被忽略。
            return true;
        }
        List<Integer> channels = channelsOf(port);
        return channels.contains(GPPortChannels.WILDCARD) || channels.contains(channel);
    }

    /**
     * 生效组的端口，按机器优先使用最重要端口的顺序排列。
     *
     * <p>顺序重要，因为此列表的每个使用者都依次处理它：配方匹配器从最先能供货的端口取输入，
     * 交付则填充最先有空位的端口。因此按优先级降序排序意味着"先用高优先级端口，
     * 只有当它们不够时才溢出到低优先级端口"——这正是让一次合成跨多个端口取料的原因。</p>
     *
     * <p>结果按当前组与当前合成缓存。每次调用都重算会让同优先级段每次都重新洗牌，
     * 于是在同一次合成里匹配器从一个端口取料而交付代码填另一个端口。
     * 组变化与合成开始时丢弃缓存，那是唯一需要新顺序的时刻。</p>
     */
    private List<GPPortBinding> sortedPorts() {
        if (this.structure == null) {
            return List.of();
        }

        Integer group = effectiveChannel();
        if (this.cachedPorts != null && Objects.equals(this.cachedPortGroup, group)
                && this.portGenerationCache == this.portGeneration) {
            return this.cachedPorts;
        }

        List<GPPortBinding> ports = new ArrayList<>();
        for (GPPortBinding port : this.structure.getPorts()) {
            if (portAllowed(port)) {
                ports.add(port);
            }
        }
        // 按优先级降序的稳定排序；平级者保持相对顺序，随后在下面按同优先级段各自洗牌。
        ports.sort(Comparator.comparingInt(this::priorityOfPort).reversed());

        Random random = this.portShuffle;
        int start = 0;
        while (start < ports.size()) {
            int end = start + 1;
            int priority = priorityOfPort(ports.get(start));
            while (end < ports.size() && priorityOfPort(ports.get(end)) == priority) {
                end++;
            }
            if (end - start > 1) {
                Collections.shuffle(ports.subList(start, end), random);
            }
            start = end;
        }

        List<GPPortBinding> frozen = List.copyOf(ports);
        this.cachedPorts = frozen;
        this.cachedPortGroup = group;
        this.portGenerationCache = this.portGeneration;
        return frozen;
    }

    /**
     * 丢弃缓存的端口顺序，使下次查询重新排序与洗牌。
     *
     * <p>在合成开始以及分组变化时调用。这些时刻之间顺序必须保持不变：配方是按某种排列匹配的，
     * 向另一种排列交付会把产物放进玩家从未指过的端口。</p>
     */
    private void invalidatePortOrder() {
        this.cachedPorts = null;
        this.portGeneration++;
    }

    /**
     * 当前生效的组。
     *
     * <p>运行中的合成优先于搜索：{@link #activeChannel} 有值时，每次端口查询都按该组回答，
     * 于是配方持续从其起始的产线取电并向其交付产物。合成之间由搜索逐组设置
     * {@link #selectedChannel}。{@code null} 表示没有组生效，整台机器可见。</p>
     */
    @Nullable
    private Integer effectiveChannel() {
        return this.activeChannel != null ? this.activeChannel : this.selectedChannel;
    }

    /**
     * 端口的优先级，不属于本模组的端口为 0。
     */
    private int priorityOfPort(GPPortBinding port) {
        if (this.level != null
                && this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
            return entity.priority();
        }
        return 0;
    }

    /**
     * 冻结或解冻每个端口的频道字段。
     *
     * <p>合成运行时如此处理，使它匹配时所用的分组无法在其下方改变。
     * 机器因任何原因停机时也会解除锁定，因为被冻结的端口在玩家看来像是坏了。</p>
     */
    private void setChannelsLocked(boolean locked) {
        if (this.structure == null || this.level == null) {
            return;
        }
        for (GPPortBinding port : this.structure.getPorts()) {
            if (this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
                entity.setChannelLocked(locked);
            }
        }
    }

    /**
     * 在当前选择下端口是否参与合成。
     *
     * <p>两个独立的过滤，且都必要。频道决定端口属于哪条产线；端口自身的运行开关决定它是否启用。
     * 关掉的端口保留其能力——管道仍可向它灌入或抽出——但机器既不从它取用也不向它交付，
     * 这就是嵌在共用墙里的部件"停用"的含义。</p>
     */
    private boolean portAllowed(GPPortBinding port) {
        if (isDynamo(port)) {
            return false;
        }
        if (this.level != null
                && this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity
                && !entity.isEnabled()) {
            return false;
        }
        return portJoins(port, effectiveChannel());
    }

    /**
     * 合成进行中返回 true。
     *
     * <p>供端口窗口使用，运行期间拒绝频道编辑：频道决定合成的输入与产物去向，
     * 中途移动会把一个按另一批端口匹配的反应改道。</p>
     */
    @SuppressWarnings("unused")
    public boolean isBusy() {
        return this.activeRecipe != null;
    }

    /**
     * 正在进行的合成所属的频道，空闲时为 {@code null}。
     */
    @Nullable
    public Integer activeChannel() {
        return this.activeChannel;
    }

    /**
     * 正在进行的合成将产出的东西，没有运行时为空的列表。
     */
    public List<GPRecipeStack> activeProducts() {
        return this.activeProducts;
    }

    /**
     * 输入端口中的能量，按生效组的端口求和。
     */
    public int storedEnergy() {
        return getStoredInputEnergy();
    }

    /**
     * 生效组内输入端口可容纳的总能量。
     */
    public int energyCapacity() {
        return getInputEnergyCapacity();
    }

    /**
     * 搜索当前正在尝试的频道，或 {@code null}。
     */
    @SuppressWarnings("unused")
    @Nullable
    public Integer selectedChannel() {
        return this.selectedChannel;
    }

    /**
     * 每个端口的频道、模式与运行开关的描述，用于察觉编辑。
     *
     * <p>配方缓存以端口里装的东西为键，而玩家编辑频道或模式不会改变这些东西。
     * 把两个字段折进这个签名并每 tick 比较，才能让这类编辑使该缓存失效，
     * 于是下次查看机器时重新分组端口，而不是复用按旧布局做出的匹配。</p>
     */
    private String groupingSignature() {
        if (this.structure == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (GPPortBinding port : this.structure.getPorts()) {
            out.append(port.pos().asLong()).append('=');
            if (this.level != null
                    && this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
                // 模式与运行开关也属于签名的一部分：它们决定一组可跑哪些配方、哪些端口参与，
                // 因此编辑其中任一者都必须像频道编辑一样丢弃缓存匹配。
                out.append(entity.channelText()).append('/').append(entity.modeText())
                        .append('/').append(entity.isEnabled() ? '1' : '0');
            } else {
                out.append(GPPortChannels.WILDCARD_TEXT).append('/')
                        .append(GPPortChannels.WILDCARD_TEXT);
            }
            out.append(';');
        }
        return out.toString();
    }

    /**
     * 端口频道自上一 tick 起有变化时丢弃配方缓存。
     *
     * <p>在搜索之前调用。清空与重载时相同的字段，使下次搜索重新查找，而不是复用陈旧结果。</p>
     */
    private void invalidateIfGroupingChanged() {
        String signature = groupingSignature();
        if (signature.equals(this.lastChannelSignature)) {
            return;
        }
        this.lastChannelSignature = signature;
        this.lastRecipeSearchVersion = -1;
        this.lastInputSignature = Integer.MIN_VALUE;
        // 频道编辑改变了各组包含哪些端口，缓存的顺序不再描述本机，必须重建。
        invalidatePortOrder();
    }

    /**
     * 机器是否开机，按界面开关所见。
     *
     * <p>与 {@code running} 方块状态不同：该标志在结构失效后仍保留（于是开关不会自己悄悄翻回去），
     * 而方块状态仅在机器成型时才为真。{@link #applyRunningState} 是唯一调和二者之处。</p>
     */
    private boolean running;

    /**
     * 重载后的机器多少 tick 内不碰端口。
     *
     * <p>两秒。故意很短：它只需挺过区块与邻居的恢复，不必是可感知的停顿。
     * 存档合成在基础 tick 之前恢复，不等这个时间；只有启动<em>新</em>工作才等。</p>
     */
    private static final int SETTLE_TICKS = 40;

    /**
     * 判定存档合成已消失前允许的查询次数。冷启动需要若干次。
     */
    private static final int RESUME_ATTEMPTS = 200;

    /**
     * 形状至少需要的机壳数。物品提示中同步写了同一个下限。
     */
    private static final int MIN_CASINGS = 8;

    /**
     * {@link #overclockLimit} 取此值表示"无上限"。
     */
    public static final int NO_OVERCLOCK_LIMIT = -1;

    /**
     * 本机最多超频多少，作为比值的分母。
     *
     * <p>{@link #NO_OVERCLOCK_LIMIT} 表示不限制，也是默认值：没人设置过的机器与设置存在之前的行为一致。</p>
     */
    private int overclockLimit = NO_OVERCLOCK_LIMIT;

    /**
     * {@link #parallelLimit} 取此值表示"总是最大并行"。
     */
    public static final int ALWAYS_MAX_PARALLEL = 0;

    /**
     * 批次/并行搜索会考虑的最大倍数。
     *
     * <p>没有可计数输入的配方除出来的上限是无穷，按无穷倍数缩放记录会构造出足以在适配检查拒绝之前
     * 耗尽堆的列表。这个上限远高于任何结构能容纳的端口数，因此从不会限制真实机器。</p>
     */
    private static final int MAX_SEARCHED_MULTIPLIER = 1 << 16;

    /**
     * 同时可运行的批次数量上限。
     *
     * <p>{@link #ALWAYS_MAX_PARALLEL} 是默认值，表示自身无上限：机器按其速度尽可能多地运行，
     * 这也是该设置存在之前每台机器的行为。</p>
     */
    private int parallelLimit = ALWAYS_MAX_PARALLEL;

    /**
     * 并行上限；{@link #ALWAYS_MAX_PARALLEL} 表示自身无上限。
     */
    public int getParallelLimit() {
        return this.parallelLimit;
    }

    /**
     * 保存并行上限。
     *
     * <p>钳制而非校验：负数没有意义，因此收敛到"总是最大"的值而不是被拒绝。</p>
     *
     * <p>当本机硬件给出上限时，也一并钳制到该值。窗口出于同样的理由钳制输入框，
     * 但数据包可以携带任意 int——玩家设置的上限与调度器执行的上限必须是同一个数，
     * 因此检查放在这里而不只是窗口里。</p>
     */
    public void setParallelLimit(int limit) {
        int sane = Math.max(ALWAYS_MAX_PARALLEL, limit);
        int ceiling = machineParallelCeiling();
        if (ceiling > 0 && sane > ceiling) {
            sane = ceiling;
        }
        if (this.parallelLimit == sane) {
            return;
        }
        this.parallelLimit = sane;
        setChanged();
        syncToClient();
    }

    /**
     * 本机最多超频多少；{@link #NO_OVERCLOCK_LIMIT} 表示无上限。
     */
    public int getOverclockLimit() {
        return this.overclockLimit;
    }

    /**
     * 本机最多超频多少，等于机器电压等级减一。
     *
     * <p>电压等级取自 {@link #effectiveEnergyTier()}（已计入双仓加成），ULV 为 1 级，
     * 因此没有可用超频次数；LV 为 2 级，可超频 1 次。完全没有能源输入端口时为 0。</p>
     */
    public int maxOverclock() {
        return Math.max(0, effectiveEnergyTier() - 1);
    }

    /**
     * 本机所属类施加的并行份数上限，0 表示没有。
     *
     * <p>与 {@link #getParallelLimit()} 分开，后者是玩家的设置，这里是硬件给出的额度。
     * 0 表示"自身无上限"，这也是该钩子存在之前每台机器的行为——有上限的子类返回一个数量即可。</p>
     */
    public int machineParallelCeiling() {
        return 0;
    }

    /**
     * 最高能源输入端口等级，以及有多少端口处于该等级。
     *
     * <p>超频上限与能量预算都要读它，因此每次查询只计算一次而不是两次。
     * 低于最高等级的部分对二者都没有贡献：它承担不了最高等级无法承担的东西，
     * 计入它会让一堆廉价端口压过一个好端口。</p>
     *
     * <p>总成只有在其自身开关打开时才计入——与 {@link #getEnergyInputHandlers()} 同一条规则，
     * 两者必须一致：普查决定机器可以要求运行什么，把它算进去会让一次无法供电的合成被启动。</p>
     */
    private GPEnergyCensus energyPortCensus() {
        if (this.structure == null || this.level == null) {
            return GPEnergyCensus.NONE;
        }
        int top = 0;
        int count = 0;

        for (GPPortBinding port : this.structure.getPorts()) {
            if (!port.isInput()) {
                continue;
            }
            if (port.kind() != GPPortKind.ENERGY && port.kind() != GPPortKind.GENERAL) {
                continue;
            }
            if (!(this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity)) {
                continue;
            }
            if (entity.mode() != GPPortMode.INPUT) {
                continue;
            }
            if (entity.kind() == GPPortKind.GENERAL && !entity.joinsEnergyChannel()) {
                // 被玩家从普查中关掉：它仍是机器可用的部件，只是不为这条线供电。
                continue;
            }
            // 用本模组自己的等级而不是基类的 tier：基类的枚举止于 IX 且此处会钳制到它，
            // 于是 UV 以上的端口都会被当作 IX，等级表的上半段会读成同一级。
            int tier = entity.portTier().level();
            if (tier > top) {
                top = tier;
                count = 1;
            } else if (tier == top) {
                count++;
            }
        }
        return new GPEnergyCensus(top, count);
    }

    /**
     * 上次搜索是否仅因成本而跳过了至少一条配方。
     */
    private boolean refusedForCost;

    /**
     * 上次搜索中因成本被拒的最便宜配方，单位 FE/t。
     *
     * <p>取最小而非最大：它是玩家最接近付得起的那条，报出它才能说明实际还差多少电。
     * 报一个昂贵的外点会让人以为缺口比真正要紧的那个更大。</p>
     *
     * <p>仅当所有匹配配方都被拒时才有意义——只要有一条付得起，机器就会跑那条，本值不会显现。</p>
     */
    private int refusedCost;

    /**
     * 机器每 tick 的最大功率上限，单位 FE/t；配方基础能耗、并行与超频都不得越过它。
     *
     * <p>最高等级的能源输入端口决定它：单个仓为标称输入功率的一半（例如 ULV 仓为 32 FE/t），
     * 两个及以上同级仓为标称输入功率的两倍（例如两个 ULV 仓为 128 FE/t）。</p>
     */
    public BigInteger maxRecipeCost() {
        GPEnergyCensus census = energyPortCensus();
        if (census.topTier() == 0) {
            return BigInteger.ZERO;
        }
        BigInteger single = GPPortTier.byLevel(census.topTier()).energyTransferExact();
        // 最高等级有两个及以上时翻倍；单个只到标称输入功率的一半。
        return census.topCount() >= 2 ? single.shiftLeft(1) : single.shiftRight(1);
    }

    /**
     * 机器运行的电压，已计入双仓加成。
     *
     * <p>单仓的电流限制不会拉低它。单个仓仍属于它自己的电压——它读作 MV 因为它是 MV 部件，
     * 它损失的是通量而不是标称等级。报一个降级后的电压会让标签与玩家实际安装的部件、
     * 以及旁边的功率数字互相矛盾，而玩家看到 MV 仓旁写着 LV，无从分辨是电流限制还是装错了部件。</p>
     *
     * <p>一对仓则达到高一级，因为两个各 1 A 的仓合成下一级电压的完整 2 A。上限为等级表顶端：
     * 加总不能凭空造出 MAX 之上的等级。</p>
     */
    public int effectiveEnergyTier() {
        GPEnergyCensus census = energyPortCensus();
        if (census.topTier() == 0) {
            return 0;
        }
        int tier = census.topTier();
        if (census.topCount() >= 2) {
            tier++;
        }
        // 用本模组自己的阶梯而不是基类的：本模组包含 UV 以上的等级，
        // 若钳制到基类的长度，这些等级都会被报成 IX。
        return Math.max(1, Math.min(GPPortTier.values().length, tier));
    }

    /**
     * 上次搜索因成本被拒的最便宜配方，单位 FE/t；没有时为 0。
     */
    public int refusedCost() {
        return this.refusedCost;
    }

    /**
     * 配方的基础成本是否在能源端口可承担的范围内。
     *
     * <p>比较的是基础值而非超频后的值。超频是玩家用功率换速度的选择，
     * 因此不该决定机器有哪些配方可跑——按加成后的成本判定，会让有意超频的机器在预算顶端一条都起不来。
     * 加成后的账单才是存储必须维持的，那里的缺口会像其他任何断电一样跳闸。</p>
     *
     * <p>在合成开始前检查而不是运行中才发现：供不起电的配方根本不该开始，
     * 因为开始它会先消耗输入，然后在第一 tick 就跳闸。</p>
     */
    public boolean withinEnergyBudget(int baseCostPerTick) {
        return baseCostPerTick <= 0
                || BigInteger.valueOf(baseCostPerTick).compareTo(maxRecipeCost()) <= 0;
    }

    /**
     * 玩家最多可要求的级数，忽略其当前设置。
     *
     * <p>这是输入框上限所用的数字。特意不用下面那个考虑设置的数值：
     * 用由某个设置推导出的值去限制该<em>设置</em>本身，会让控件咬到自己的尾巴——
     * 一旦调低就再也无法调高。</p>
     */
    public int overclockCeiling() {
        return maxOverclock();
    }

    /**
     * 在配方发话之前，本机最多可施加的级数。
     *
     * <p>只由等级与玩家设置回答：{@code -1} 表示"到等级允许的极限"，其他值即玩家自设的上限。
     * 某条配方实际付得起多少是另一个问题，按配方单独回答——一级会让账单翻四倍，
     * 因此昂贵的配方可能只够到这个数字的一小部分。</p>
     */
    public int reachableOverclock() {
        int tierCeiling = maxOverclock();
        if (tierCeiling <= 0) {
            return 0;
        }
        int wanted = this.overclockLimit < 0 ? tierCeiling : this.overclockLimit;
        return Math.clamp(wanted, 0, tierCeiling);
    }

    /**
     * 正在运行的东西所用的级数，空闲时为上限。
     */
    public int effectiveOverclock() {
        return this.activeRecipe == null
                ? reachableOverclock() : this.activeOverclock;
    }

    /**
     * {@code steps} 级超频下每 tick 的能量成本。
     *
     * <p>每一级把速率翻四倍而把运行时间减半，因此一次合成的总成本翻倍。精确且不设上限：
     * 这个数字只需在决定能装下多少份与多少级时可比，在此设上限会让巨型机器表现得像只是较大。
     * 必须用 {@code int} 的地方——FE API——在使用点才饱和。</p>
     */
    private static BigInteger overclockedCost(BigInteger baseCost, int steps) {
        return baseCost.multiply(BigInteger.valueOf(4).pow(steps));
    }

    /**
     * {@code steps} 级超频下的运行时间（tick），不低于 1。
     *
     * <p>这个下限正是"多超频只多花钱"规则的全部意义：一旦合成降到 1 tick 就没有可减半的东西，
     * 再多的级数只会继续抬高账单而不改变速度。</p>
     */
    private static int overclockedLength(int baseLength, int steps) {
        int length = baseLength;
        for (int step = 0; step < steps; step++) {
            length = Math.max(1, length >> 1);
        }
        return Math.max(1, length);
    }

    /**
     * 配方在本主机上的实际运行时间，未计超频。
     *
     * <p>基础反应釜的二级是围绕同一控制器的更大形状，每条配方在其上快五分之一。
     * 作用于基础时长而非最终值，使超频的合成获得同样的相对收益；1 tick 的下限仍然成立，
     * 因为无论叠加多少，合成都不可能短于 1 tick。</p>
     *
     * <p>只有基础反应釜有二级——其他机器对 {@link #structureTier()} 回答默认值，因此原样通过。</p>
     */
    private int tieredLength(int baseLength) {
        if (this.structureTier <= DEFAULT_STRUCTURE_TIER) {
            return baseLength;
        }
        // 快四分之一，向下取整但不为零：短合成的 25% 可能不足 1 tick，
        // 而瞬间完成的配方会完全跳过扣电。
        return Math.max(1, baseLength - baseLength / 4);
    }

    /**
     * 把固定的超频级数应用到刚开始的合成上。
     */
    private void applyOverclock(GPMatchedRecipe recipe) {
        // 记录里的 int 已经饱和，因此精确账单由 runCost 重建，它由 parallelRecipe 填入。
        // 批次不改变账单，所以并行数值直接沿用；没有并行时 runCost 为零，改用记录中的值。
        if (this.runCost.signum() <= 0) {
            this.runCost = BigInteger.valueOf(recipe.energyPerTick());
        }

        BigInteger ceiling = maxRecipeCost();
        int steps = reachableOverclock();
        while (steps > 0 && overclockedCost(this.runCost, steps).compareTo(ceiling) > 0) {
            steps--;
        }

        this.activeOverclock = steps;
        this.maxProgress = overclockedLength(tieredLength(recipe.processingTime()),
                this.activeOverclock);
        this.progress = 0;
        this.setChanged();
        syncToClient();
    }

    /**
     * 保存超频上限。
     *
     * <p>钳制而非校验：小于 {@code -1} 的值没有意义，因此收敛到不限制的值而不是被拒绝——
     * 输入框里的笔误应让机器仍可用，而不是悄悄失效。</p>
     */
    public void setOverclockLimit(int limit) {
        int sane = Math.max(limit, NO_OVERCLOCK_LIMIT);
        if (this.overclockLimit == sane) {
            return;
        }
        this.overclockLimit = sane;
        setChanged();
        syncToClient();
    }

    /**
     * 本实体刚从磁盘读回、尚未重新扫描其形状时为 true。
     *
     * <p>载入后的扫描看起来与玩家刚建造完成后的扫描一模一样，但两者不能做同样的事：
     * 被手动关掉的机器必须保持关闭。这个标志用于区分二者——在 {@link #loadAdditional} 中置位，
     * {@link #formStructure} 首次成功时清除。</p>
     */
    private boolean restoredFromDisk;

    protected AbstractGPHostBE(
            BlockEntityType<?> type,
            BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * 本模组 id 的本地副本。
     *
     * <p>刻意不引用 {@code GoldenParadigm.MODID}：那是实现层的入口类，api 包一旦 import 它，
     * api 就再也无法脱离实现层编译或复用。值必须与 {@code neoforge.mods.toml} 里的 modid 一致。</p>
     */
    private static final String MODID = "goldenparadigm";

    protected ResourceLocation getPatternId() {
        return patternIdForTier(this.structureTier);
    }

    /**
     * 某层级对应的结构文件 id。
     *
     * <p>建造路径要在放置前按手持投影器数量选择层级，因此需要按层级问 id，而不能只读当前
     * {@link #structureTier}。层级本身仍由 {@link #setStructureTier(int)} 落到实体上。</p>
     */
    public ResourceLocation patternIdForTier(int tier) {
        return ResourceLocation.fromNamespaceAndPath(MODID, structureId(tier));
    }

    /**
     * 某层级使用的结构文件，相对于 {@code multiblock/structures}。
     *
     * <p>一级沿用朴素的机器结构名，使每个既有存档与结构文件保持不变；更高层级追加 {@code _t<层级>}。</p>
     */
    public String structureId(int tier) {
        return tier <= DEFAULT_STRUCTURE_TIER ? structureName() : structureName() + "_t" + tier;
    }

    /**
     * 玩家手持某一数量的投影器所请求的层级。
     *
     * <p>一个投影器表示基础形状；更多表示最高层级。写成按数量计算的规则而不是逐物品选择，
     * 是为了让投影器保持为普通物品——没有组件要检查，而手持数量玩家本就看得见。</p>
     *
     * <p>钳制到 {@link #MAX_STRUCTURE_TIER}，因此一叠 64 个并不意味着 64 级。</p>
     */
    public static int tierForProjectorCount(int count) {
        if (count <= 1) {
            return DEFAULT_STRUCTURE_TIER;
        }
        return MAX_STRUCTURE_TIER;
    }

    /**
     * 某层级是否有为其编写的形状。
     *
     * <p>检查而不是假定：某台机器可能只有基础形状，此时手持一叠投影器不得声称一个没有结构文件
     * 描述的层级。</p>
     */
    public boolean hasTier(int tier) {
        return GPStructurePatterns.layout(
                ResourceLocation.fromNamespaceAndPath(MODID, structureId(tier))) != null;
    }

    /**
     * 本主机当前由哪一层级的形状装配而成，或正在建造哪一层级。
     */
    public int structureTier() {
        return this.structureTier;
    }

    /**
     * 当前已装配形状占用、且不含控制器的格子。
     *
     * <p>一级升二级时，这些格子允许被二级建造原地覆盖；返回副本，因为调用方会在
     * {@link #setStructureTier(int)} 清除旧结构之前把它交给建造器。</p>
     */
    public List<BlockPos> formedStructureCells() {
        return this.structure == null
                ? List.of() : List.copyOf(this.structure.getBlocksExcludingMaster());
    }

    /**
     * 让主机改用另一层级的形状。
     *
     * <p>已装配的机器允许升级：调用方会先把旧形状的格子交给建造器原地替换，再提交新层级。
     * 降级仍然拒绝——那会拆掉更高级的形状，必须由玩家手动处理。</p>
     *
     * @return 层级是否已应用
     */
    public boolean setStructureTier(int tier) {
        int wanted = Math.clamp(tier, DEFAULT_STRUCTURE_TIER, MAX_STRUCTURE_TIER);
        if (wanted == this.structureTier) {
            return false;
        }
        // 已装配的机器只允许升到更高层级；降级会拆掉高级形状，必须由玩家手动处理。
        // 升级时旧形状的格子会被建造器原地覆盖，见 formedStructureCells()。
        if (isFormed() && wanted < this.structureTier) {
            return false;
        }
        this.structureTier = wanted;
        // 旧的装配（若有）是按另一个形状匹配的，不得留存。
        invalidateStructure();
        setChanged();
        syncToClient();
        refreshStructure();
        return true;
    }

    /**
     * 本机形状所用的墙体方块。
     *
     * <p>在此读取而不是就地比较，使子类可以回答自己的机壳，而结构检查不必知道它正在为哪台机器工作。</p>
     */
    protected abstract Block casingBlock();

    /**
     * 玩家未重命名时，本机所用的翻译键。
     */
    protected abstract String nameKey();

    /**
     * 机器本身不缓存能量。
     *
     * <p>能量只存在于能源输入端口，并由 {@link #getStoredInputEnergy()} 与
     * {@link #getInputEnergyCapacity()} 汇总。内部缓冲区容量为 0，
     * 于是界面槽里显示的永远只有端口里的能量；没有能源端口时就是空的。</p>
     */
    protected int getEnergyCapacity() {
        return 0;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player) {
        // 让玩家看到正在进行的合成：产物广播只在状态切换时触发，
        // 没有这一步，产物列表会一直空到当前批次结束。
        if (player instanceof ServerPlayer serverPlayer) {
            sendProductsTo(serverPlayer);
        }
        return createHostMenu(containerId, inventory);
    }

    /**
     * 创建本机窗口的工厂钩子。
     *
     * <p>窗口类是各机器自己的实现：用基础反应釜的窗口去开高级反应釜，客户端会请求一个
     * 以其他 id 注册的菜单类型。因此 api 只声明"要一个用 {@link #menuType()} 打开的菜单"，
     * 具体交给实现方。</p>
     *
     * <p>做成抽象而不是给出默认实现，是为了让漏实现的机器在编译期就暴露出来，
     * 而不是在运行时打开窗口时才失败。</p>
     */
    protected abstract AbstractContainerMenu createHostMenu(
            int containerId, @NotNull Inventory inventory);

    /**
     * 本机打开的窗口类型。
     *
     * <p>做成钩子是因为菜单类型决定客户端构建哪个界面：用基础类型打开高级反应釜会请求一个以
     * 其他 id 注册的窗口，界面根本不会出现。</p>
     */
    protected abstract MenuType<?> menuType();

    /**
     * 是否可以寻找配方。
     *
     * <p>该开关只拦<em>启动</em>工作：已在运行的配方允许在机器关闭后完成，
     * 因为中途停止会悄悄吞掉输入。方块状态仍立即翻转为关，
     * 因此界面按钮与贴图与玩家的点击一致。</p>
     */
    private boolean mayStartRecipe() {
        return this.running;
    }

    /**
     * 以断电为由丢弃当前配方。
     *
     * <p>在某 tick 的能量抽取无法满足，或形状被判定为损坏时调用。按机器的约定这是破坏性的：
     * 进度被复位，已消耗的输入<em>不</em>退还，也不产出任何东西。
     * 机器还会自行关闭且不会自行重启，因此必须由玩家查看。</p>
     */
    private void tripBreaker() {
        tripBreaker(GPHostStatus.NO_ENERGY);
    }

    /**
     * 丢弃当前配方并关闭机器，同时记录原因。
     *
     * <p>按机器的约定这是破坏性的：进度被复位，已消耗的输入<em>不</em>退还，也不产出任何东西。
     * 机器也不会自行重启，因此必须由玩家查看。</p>
     */
    @SuppressWarnings("SameParameterValue")
    private void tripBreaker(GPHostStatus reason) {
        GPAccidentNoticeStore.AccidentDetail accidentDetail =
                reason == GPHostStatus.NO_ENERGY ? captureAccidentDetail() : null;
        this.activeRecipe = null;
        // 与合成一同清空，理由同 completeRecipe 中的清理：applyOverclock 依据 runCost
        // 为下一次合成定价，残留的数字会被计到一个已不再运行的合成上。
        this.runCost = BigInteger.ZERO;
        this.runCopies = 1;
        this.progress = 0;
        this.maxProgress = 0;
        clearRollState();
        // 玩家重新开机后强制做一次新的搜索。
        this.lastRecipeSearchVersion = -1;
        this.lastInputSignature = Integer.MIN_VALUE;
        this.running = false;
        this.stopReason = reason;
        // 合成已消失，端口重新可编辑。
        this.activeChannel = null;
        this.activeMode = null;
        this.selectedChannel = null;
        setChannelsLocked(false);
        setChanged();
        syncToClient();
        applyRunningState();
        // 跳闸的机器不再运行任何东西，因此界面停止列出产物。
        this.activeProducts = List.of();
        this.activeProcessingTime = 0;
        broadcastProducts();
        if (reason == GPHostStatus.NO_ENERGY) {
            notifyOwnerOfAccident(GPAccidentNoticeStore.AccidentKind.POWER_TRIP,
                    accidentDetail);
        }
    }

    /**
     * 在清空活动配方之前抓取事故详情：配方 ID、份数、每 tick 功率、配方总电量 × 份数，
     * 以及本次实际被扣掉的全部输入（含概率过滤与份数缩放）。
     */
    private GPAccidentNoticeStore.AccidentDetail captureAccidentDetail() {
        int copies = Math.max(1, this.runCopies);
        if (this.activeRecipe == null
                || !(this.activeRecipe.recipe() instanceof GPRecipe recipe)) {
            return new GPAccidentNoticeStore.AccidentDetail(
                    "", copies,
                    GPAccidentNoticeStore.formatDetailEnergy(BigInteger.ZERO, "FE/t"),
                    GPAccidentNoticeStore.formatDetailEnergy(BigInteger.ZERO, "FE"),
                    List.of());
        }
        ResourceLocation recipeId = recipeIdOf(this.activeRecipe);
        BigInteger power = activePowerDraw();
        BigInteger energy = BigInteger.valueOf(recipe.totalEnergy())
                .multiply(BigInteger.valueOf(copies));
        int consumedCopies = copiesOf(this.activeRecipe);
        List<GPRecipeStack> lostInputs = new ArrayList<>();
        for (GPRecipeStack entry : consumedInputsOf(recipe)) {
            long amount = entry.amount() * (long) consumedCopies;
            if (amount <= 0L) {
                continue;
            }
            lostInputs.add(new GPRecipeStack(entry.kind(), entry.id(), amount,
                    entry.tag(), entry.chance()));
        }
        return new GPAccidentNoticeStore.AccidentDetail(
                recipeId == null ? "" : recipeId.toString(),
                copies,
                GPAccidentNoticeStore.formatDetailEnergy(power, "FE/t"),
                GPAccidentNoticeStore.formatDetailEnergy(energy, "FE"),
                lostInputs);
    }

    /** 跳电或结构失效事故发生时通知主机摆放者及其队伍成员；离线时由通知队列保存到下次上线。无主人时通知范围内最近玩家。 */
    private void notifyOwnerOfAccident(GPAccidentNoticeStore.AccidentKind kind,
                                       GPAccidentNoticeStore.AccidentDetail detail) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.placerUuid == null) {
            if (!GPMultiblockConfig.ownerlessAccidentMessages()) {
                return;
            }
            long nowMillis = System.currentTimeMillis();
            boolean sent = GPAccidentNoticeStore.notifyNearest(
                    serverLevel,
                    getDisplayName(),
                    this.worldPosition,
                    serverLevel.dimension().location(),
                    nowMillis,
                    nowMillis,
                    kind,
                    detail);
            if (!sent) {
                long nextAttemptTick = serverLevel.getServer().overworld().getGameTime()
                        + GPMultiblockConfig.ownerlessAccidentRetryTicks();
                GPAccidentNoticeStore.queueOwnerless(
                        serverLevel,
                        getDisplayName(),
                        this.worldPosition,
                        serverLevel.dimension().location(),
                        nowMillis,
                        nextAttemptTick,
                        kind,
                        detail);
            }
            return;
        }
        GPAccidentNoticeStore.notifyOwner(
                serverLevel,
                this.placerUuid,
                getDisplayName(),
                this.worldPosition,
                serverLevel.dimension().location(),
                System.currentTimeMillis(),
                kind,
                detail);
    }

    /** 连续加工换下一单前结构检查失败：按无配方损失的结构失效事故处理。 */
    private void reportStructureFailureBetweenRecipes() {
        if (!(this.level instanceof ServerLevel)) {
            return;
        }
        invalidateStructure();
        notifyOwnerOfAccident(
                GPAccidentNoticeStore.AccidentKind.STRUCTURE_FAILURE,
                GPAccidentNoticeStore.AccidentDetail.structureOnlyDetail(
                        this.structureProblem.describe()));
    }

    /** 当前是否处于因电力不足而停机状态（供离线事故通知上线时复核）。 */
    public boolean isStoppedForPowerTrip() {
        return !this.running && this.stopReason == GPHostStatus.NO_ENERGY;
    }

    /** 当前是否处于因结构不完整而停机状态（供离线事故通知上线时复核）。 */
    public boolean isStoppedForBrokenStructure() {
        return !this.running && this.stopReason == GPHostStatus.BROKEN_STRUCTURE;
    }

    public GPHostStructureProblem structureProblem() {
        return this.structureProblem;
    }

    /**
     * 状态行此刻应显示的内容。
     *
     * <p>顺序体现了优先级：未装配的机器绝不声称正在处理，而真正在运行的合成优先于普通空闲外观。</p>
     *
     * <p>{@link GPHostStatus#STARTING} 有意暂不产生。它是为预热阶段（第一个 tick 付费之前能量仍在流入）
     * 预留的，界面已经会绘制它；在该阶段存在之前，已开机的机器算作空闲。</p>
     */
    public GPHostStatus getStatus() {
        if (!isFormed()) {
            return GPHostStatus.BROKEN_STRUCTURE;
        }
        // 合成优先。已关闭的机器仍会完成它已经取走输入的批次，
        // 此时报告开关的原因，会让玩家以为合成已被丢弃，而它其实还在运行。
        if (isGenerator() && this.fuelPaused) {
            return GPHostStatus.PAUSED;
        }
        if (this.activeRecipe != null) {
            return GPHostStatus.PROCESSING;
        }
        if (!this.running) {
            return this.stopReason;
        }
        if (this.refusedForCost) {
            return GPHostStatus.INSUFFICIENT_ENERGY_HATCH;
        }
        return GPHostStatus.IDLE;
    }

    /**
     * 当前配方的进度（tick），没有运行时为 0。
     */
    public int getRecipeProgress() {
        return this.activeRecipe == null ? 0 : this.progress;
    }

    /**
     * 当前配方的总时长（tick），没有运行时为 0。
     */
    public int getRecipeLength() {
        return this.activeRecipe == null ? 0 : this.maxProgress;
    }

    /**
     * 推进当前配方。
     *
     * <p>三点与基类默认不同：只有开关打开时才接新活；某 tick 付不起电就直接跳闸，
     * 而不是像基类那样静默重试到“快完成”永远卡住；形状一旦失效立刻跳闸，
     * 反应不能落进一个已经不存在的结构里。</p>
     *
     * <p>先付费再推进：付不起的那一 tick 不推进进度。</p>
     */
    protected void tickRecipe(Level level) {
        if (this.settleTicks > 0) {
            this.settleTicks--;
            return;
        }
        if (this.structure == null) {
            return;
        }
        if (isGenerator()) {
            tickGenerator(level);
            return;
        }

        if (this.activeRecipe == null) {
            // 关闭表示不接新活；它不会停止已经在运行的合成。
            if (!mayStartRecipe()) {
                return;
            }
            // 空闲时一秒才找一次配方；正在跑的批次照常推进，合成完成后的下一单也在本方法
            // 末尾直接接上，不受这个冷却影响。
            if (this.recipeSearchCooldown > 0) {
                this.recipeSearchCooldown--;
                return;
            }
            this.recipeSearchCooldown = recipeSearchIntervalTicks();
            // 玩家可能自上次尝试以来改了端口频道。缓存以内容为键，而频道编辑不会改变内容，
            // 因此必须在此丢弃，否则机器会一直按旧分组匹配。
            invalidateIfGroupingChanged();
            // 区块重载与端口变化可能让形状变陈旧；陈旧的形状绝不能启动反应。
            if (!this.structure.isFullyLoaded(level)) {
                return;
            }
            GPMatchedRecipe found = findLockedRecipe(level);
            if (found == null) {
                return;
            }
            // 真开始之前扫一次形状：周期扫描之外，玩家可能刚刚拆掉了一块。
            // 只跳过本次开工，不在这里判死——拆换仓室的瞬间不该让机器停机。
            if (!this.structure.isFullyLoaded(level) || !this.structure.stillValid(level)) {
                return;
            }
            // 先并行，再批次。并行放大每 tick 的账单而不改变时长，所以必须在超频于该账单中找余量之前完成；
            // 批次只是拉长一条短配方且不额外耗电，因此放在最后。
            GPMatchedRecipe parallelised = parallelRecipe(found);
            GPMatchedRecipe batched = batchRecipe(parallelised);
            if (!startRecipe(batched)) {
                // 输入不足或产物无处可放；稍后的 tick 再试。
                this.selectedChannel = null;
                this.selectedMode = null;
                return;
            }
            // 固定这条配方来源的组。从这里开始合成所做的一切——取电、交付产物——都留在这个组内，
            // 于是之后对端口的重排无法把结果送到另一条产线。
            this.activeChannel = this.selectedChannel;
            this.activeMode = this.selectedMode;
            // 仅为本次合成重新洗牌：端口在其整个运行期保持一种顺序，使取用的输入与交付的输出一致，
            // 而下一次合成可以按不同顺序抽取它们。
            this.portShuffle = new Random(level.getRandom().nextLong());
            invalidatePortOrder();
            setChannelsLocked(true);
            // 输入在合成开始时就离开端口，因此机器里的内容始终反映还欠什么。
            // 若在完成时扣料，玩家就能在合成中途把材料取回，却仍收到产物。
            // 先抽取：同一次抽取必须决定取走哪些条目、产出哪些条目，且必须覆盖本次运行的所有份数，
            // 而不是逐份分别抽取。
            rollChances(batched);
            consumeInputs(batched);
            // 现在反应才真正开始运行，因此客户端从此刻起显示它。
            // 上报的是批次后的配方，使列出的数量与速率与本次运行实际消耗和产出的相符，
            // 而不是单份的数字。
            this.activeProducts = productsOf(batched);
            this.activeProcessingTime = batched.processingTime();
            // 缩短运行时间并抬高每 tick 账单。放在 startRecipe 之后执行，因为那里设置的是未修正的时长，
            // 这样两者对"哪个合成在运行"不会给出不同答案。
            applyOverclock(batched);
            // 贴图现在跟随合成，因此必须在其开始的瞬间刷新——
            // 已经没有一个常驻的"开关已打开"状态能让它碰巧看起来正确。
            applyRunningState();
            broadcastProducts();
            return;
        }

        // 形状是否还成立交给每 10 秒一次的扫描判定；逐 tick 重扫会让玩家拆换仓室的瞬间就停机。

        // 按合成开始时固定的速率计费，这正是超频换来的东西。
        BigInteger bill = activePowerDraw();
        if (bill.signum() > 0 && !consumeEnergy(bill)) {
            tripBreaker();
            return;
        }

        this.progress++;
        this.setChanged();
        if (this.progress < this.maxProgress) {
            return;
        }

        completeRecipe();
        // 继续往下执行而不是返回，使下一单能在同一个 tick 开始。
        // 在此返回会让每个批次之间浪费一个 tick 的空闲，在快配方上就是可见的输出速率抖动。
        if (!mayStartRecipe()) {
            return;
        }
        if (!this.structure.isFullyLoaded(level)) {
            return;
        }
        GPMatchedRecipe next = findLockedRecipe(level);
        if (next == null) {
            return;
        }
        // 接下一单前确认形状仍然成立：瞬时缺块按结构失效事故处理，而不是静默停在
        // 已失效的结构里继续找配方。区块未加载无法判断，保持原来的跳过行为。
        if (!this.structure.isFullyLoaded(level)) {
            return;
        }
        if (!this.structure.stillValid(level)) {
            reportStructureFailureBetweenRecipes();
            return;
        }
        // 先并行，再批次：并行放大每 tick 账单而不改变时长，
        // 因此必须在超频于该账单中找余量之前计入价格。
        GPMatchedRecipe nextParallel = parallelRecipe(next);
        GPMatchedRecipe nextBatched = batchRecipe(nextParallel);
        if (!startRecipe(nextBatched)) {
            this.selectedChannel = null;
            this.selectedMode = null;
            return;
        }
        this.activeChannel = this.selectedChannel;
        this.activeMode = this.selectedMode;
        this.portShuffle = new Random(level.getRandom().nextLong());
        invalidatePortOrder();
        setChannelsLocked(true);
        rollChances(nextBatched);
        consumeInputs(nextBatched);
        this.activeProducts = productsOf(nextBatched);
        this.activeProcessingTime = nextBatched.processingTime();
        applyOverclock(nextBatched);
        applyRunningState();
        broadcastProducts();
    }

    /**
     * 产能机器的每 tick 推进：把热值缓存按动力仓功率写成 FE，缓存耗尽时交付余料并接下一轮。
     *
     * <p>按澄清后的暂停规则：
     * 缓存不足 1t 且动力仓能接受 1t 时，先把缓存全部转存清空，立即接着烧下一份燃料并补足
     * 这一 tick 剩余的输出预算；只能接受缓存时，清空缓存、结算本轮并暂停；连缓存都接受不了
     * 则保持缓存原样暂停。打开溢出销毁时，动力仓装不下的能量部分被丢弃，不会因此暂停。</p>
     */
    private void tickGenerator(Level level) {
        int power = generatorRatedPower();
        if (power <= 0) {
            return;
        }
        // 运行中也要感应端口启停：玩家关掉输出总线后，本轮结束的余料不应再落进它。
        invalidateIfGroupingChanged();

        if (this.fuelPaused) {
            if (--this.fuelPauseCheckCooldown > 0) {
                return;
            }
            this.fuelPauseCheckCooldown = FUEL_PAUSE_CHECK_TICKS;
            if (!generatorPauseCanResume(power)) {
                return;
            }
            this.fuelPaused = false;
            applyRunningState();
            this.setChanged();
            syncToClient();
        }

        if (this.activeRecipe == null) {
            if (!mayStartRecipe()) {
                return;
            }
            if (this.recipeSearchCooldown > 0) {
                this.recipeSearchCooldown--;
                return;
            }
            this.recipeSearchCooldown = recipeSearchIntervalTicks();
            invalidateIfGroupingChanged();
            if (this.structure != null && !this.structure.isFullyLoaded(level)) {
                return;
            }
            startGeneratorCycle(level, true);
            return;
        }

        IEnergyStorage dynamo = generatorActiveDynamoStorage();
        if (!this.voidOutput) {
            boolean canFull = dynamo != null
                    && dynamo.receiveEnergy(power, true) >= power;
            if (!canFull) {
                if (this.fuelBuffer > 0L && this.fuelBuffer < (long) power
                        && dynamo != null
                        && dynamo.receiveEnergy((int) this.fuelBuffer, true)
                        >= (int) this.fuelBuffer) {
                    // 只能接受缓存：清空缓存、结算本轮余料，然后进入暂停。
                    dynamo.receiveEnergy((int) this.fuelBuffer, false);
                    this.fuelBuffer = 0L;
                    completeRecipe();
                    enterGeneratorPause();
                    return;
                }
                enterGeneratorPause();
                return;
            }
        }

        long oneSecondOutput = (long) power * 20L;
        while (this.activeRecipe != null
                && this.fuelBuffer < oneSecondOutput
                && mayStartRecipe()
                && tryRefillGeneratorBuffer(level, power)) {
            // 继续检测下一份燃料，直到缓存超过 1 秒输出功或没有可用燃料与输出空间。
        }

        int remaining = power;
        boolean burnedAny = false;
        while (remaining > 0 && this.activeRecipe != null) {
            if (this.fuelBuffer <= 0L) {
                // 上一份燃料已经耗尽：先交余料，再立即尝试下一份，可能来自其他频道与优先级。
                completeRecipe();
                if (this.structure != null && (!mayStartRecipe()
                        || !this.structure.isFullyLoaded(level)
                        || !this.structure.stillValid(level)
                        || !startGeneratorCycle(level, false))) {
                    break;
                }
            }
            long amount = Math.min(this.fuelBuffer, (long) remaining);
            if (amount <= 0L) {
                break;
            }
            IEnergyStorage destination = generatorActiveDynamoStorage();
            int requested = (int) amount;
            if (this.voidOutput) {
                if (destination != null) {
                    destination.receiveEnergy(requested, false);
                }
            } else {
                if (destination == null
                        || destination.receiveEnergy(requested, true) < requested) {
                    enterGeneratorPause();
                    return;
                }
                destination.receiveEnergy(requested, false);
            }
            this.fuelBuffer -= amount;
            remaining -= requested;
            this.progress++;
            burnedAny = true;
            this.setChanged();

            if (this.fuelBuffer <= 0L) {
                completeRecipe();
                if (remaining > 0) {
                    if (this.structure != null && (!mayStartRecipe()
                            || !this.structure.isFullyLoaded(level)
                            || !this.structure.stillValid(level)
                            || !startGeneratorCycle(level, false))) {
                        break;
                    }
                }
            }
        }

        if (this.activeRecipe == null && remaining == 0) {
            // 正好在 tick 边界耗尽：立即接下一轮，避免多一 tick 空闲。
            if (this.structure != null && mayStartRecipe()
                    && this.structure.isFullyLoaded(level)
                    && this.structure.stillValid(level)) {
                startGeneratorCycle(level, true);
            }
            return;
        }

        if (this.activeRecipe == null) {
            this.setChanged();
            syncToClient();
            return;
        }

        if (!this.voidOutput && !burnedAny) {
            enterGeneratorPause();
        }
        syncToClient();
    }

    private void enterGeneratorPause() {
        this.fuelPaused = true;
        this.fuelPauseCheckCooldown = FUEL_PAUSE_CHECK_TICKS;
        applyRunningState();
        this.setChanged();
        syncToClient();
    }

    private boolean generatorPauseCanResume(int power) {
        if (this.voidOutput) {
            return true;
        }
        IEnergyStorage dynamo = generatorActiveDynamoStorage();
        if (dynamo == null) {
            return false;
        }
        if (this.activeRecipe == null) {
            return dynamo.receiveEnergy(power, true) >= power;
        }
        if (this.fuelBuffer <= 0L) {
            return dynamo.receiveEnergy(power, true) >= power;
        }
        if (this.fuelBuffer < (long) power) {
            return dynamo.receiveEnergy((int) this.fuelBuffer, true)
                    >= (int) this.fuelBuffer;
        }
        return dynamo.receiveEnergy(power, true) >= power;
    }

    /**
     * 搜索当前频道组时，发电机是否具备开工条件。
     *
     * <p>未开溢出销毁时，必须在本组内有启用的动力仓并能装下 1 tick 输出；连续衔接下一份燃料时
     * 允许暂时装不下整 tick（{@link #generatorAllowPartialRoom}），随后只补足剩余预算。
     * 物品输出空间交给 {@link #canOutput}，它在溢出销毁时恒为可接受。</p>
     */
    private boolean generatorGroupStartFeasible(GPMatchedRecipe matched) {
        if (!isGenerator()) {
            return true;
        }
        int power = generatorRatedPower();
        if (power <= 0) {
            return false;
        }
        if (!this.voidOutput) {
            IEnergyStorage dynamo = generatorActiveDynamoStorage();
            if (dynamo == null) {
                return false;
            }
            if (!this.generatorAllowPartialRoom
                    && dynamo.receiveEnergy(power, true) < power) {
                return false;
            }
        }
        return canOutput(matched);
    }

    /**
     * 尝试开始一轮燃料加工：先确认配方匹配、动力仓条件，再扣燃料并写入热值缓存。
     *
     * @param requirePowerRoom 是否要求动力仓此刻能装下整 tick 输出；同一 tick 内衔接下一份燃料时
     *                         为 {@code false}，只检查本组存在可用的能量出口
     */
    private boolean startGeneratorCycle(Level level, boolean requirePowerRoom) {
        return startGeneratorCycle(level, requirePowerRoom, 0L);
    }

    private boolean startGeneratorCycle(Level level, boolean requirePowerRoom, long carriedBuffer) {
        int power = generatorRatedPower();
        if (power <= 0) {
            return false;
        }
        this.generatorAllowPartialRoom = !requirePowerRoom;
        GPMatchedRecipe found;
        try {
            found = findLockedRecipe(level);
        } finally {
            this.generatorAllowPartialRoom = false;
        }
        if (found == null) {
            this.selectedChannel = null;
            this.selectedMode = null;
            return false;
        }
        return beginGeneratorCycle(level, found, requirePowerRoom, carriedBuffer,
                this.selectedChannel, this.selectedMode);
    }

    private boolean beginGeneratorCycle(Level level, GPMatchedRecipe found, boolean requirePowerRoom,
                                        long carriedBuffer, @Nullable Integer channel, @Nullable Integer mode) {
        int power = generatorRatedPower();
        if (power <= 0 || !(found.recipe() instanceof GPCoalGeneratorRecipe fuelRecipe)) {
            this.selectedChannel = null;
            this.selectedMode = null;
            return false;
        }
        long fuelValue = fuelRecipe.fuelValue();
        if (fuelValue <= 0L) {
            this.selectedChannel = null;
            this.selectedMode = null;
            return false;
        }
        if (!this.voidOutput) {
            IEnergyStorage dynamo = generatorActiveDynamoStorage();
            if (dynamo == null
                    || (requirePowerRoom && dynamo.receiveEnergy(power, true) < power)) {
                this.selectedChannel = null;
                this.selectedMode = null;
                return false;
            }
        }
        if (this.structure != null && (!this.structure.isFullyLoaded(level) || !this.structure.stillValid(level))) {
            this.selectedChannel = null;
            this.selectedMode = null;
            return false;
        }
        int copies = generatorFuelCopies(found, fuelValue, power, carriedBuffer);
        GPMatchedRecipe cycle = copies > 1
                ? scaleGeneratorRecipe(found, copies) : found;
        this.activeChannel = channel;
        this.activeMode = mode;
        this.selectedChannel = channel;
        this.selectedMode = mode;
        this.runCopies = copies;
        this.runCost = BigInteger.ZERO;
        if (!startRecipe(cycle)) {
            this.runCopies = 1;
            this.activeChannel = null;
            this.activeMode = null;
            this.selectedChannel = null;
            this.selectedMode = null;
            return false;
        }

        this.portShuffle = new Random(level.getRandom().nextLong());
        invalidatePortOrder();
        setChannelsLocked(true);
        rollChances(cycle);
        consumeInputs(cycle);
        long totalFuelValue = carriedBuffer + fuelValue * copies;
        long burnTicks = Math.max(1L, (totalFuelValue + power - 1L) / power);
        this.activeProducts = productsOf(cycle);
        this.activeProcessingTime = (int) Math.min(Integer.MAX_VALUE, burnTicks);
        this.maxProgress = (int) Math.min(Integer.MAX_VALUE, burnTicks);
        this.progress = 0;
        this.fuelBuffer = totalFuelValue;
        this.fuelBufferTotalValue = totalFuelValue;
        this.fuelPaused = false;
        this.fuelPauseCheckCooldown = 0;
        applyRunningState();
        broadcastProducts();
        return true;
    }

    /**
     * 缓存低于 1 秒输出功时，立即寻找下一份燃料并结转剩余缓存启动新燃料周期。
     *
     * <p>先确认新燃料与当前周期尚未交付的余料能同时放进输出仓，再结算旧周期产物；
     * 新周期的目标热值严格高于 1 秒输出功，份数仍受燃料数量与输出仓剩余空间限制。</p>
     */
    private boolean tryRefillGeneratorBuffer(Level level, int power) {
        if (this.activeRecipe == null || !mayStartRecipe()) {
            return false;
        }
        long oneSecondOutput = (long) power * 20L;
        if (this.fuelBuffer <= 0L || this.fuelBuffer >= oneSecondOutput) {
            return false;
        }
        if (this.structure == null
                || !this.structure.isFullyLoaded(level)
                || !this.structure.stillValid(level)) {
            return false;
        }
        Integer runningChannel = this.activeChannel;
        Integer runningMode = this.activeMode;
        Integer savedSelectedChannel = this.selectedChannel;
        Integer savedSelectedMode = this.selectedMode;
        this.generatorAllowPartialRoom = true;
        GPMatchedRecipe found;
        try {
            found = findLockedRecipe(level);
        } finally {
            this.generatorAllowPartialRoom = false;
        }
        Integer foundChannel = this.selectedChannel;
        Integer foundMode = this.selectedMode;
        this.selectedChannel = savedSelectedChannel;
        this.selectedMode = savedSelectedMode;
        if (found == null
                || !(found.recipe() instanceof GPCoalGeneratorRecipe fuelRecipe)
                || fuelRecipe.fuelValue() <= 0L
                || !generatorPendingOutputsAllow(found)) {
            return false;
        }
        long carried = this.fuelBuffer;
        this.completeRecipe();
        return beginGeneratorCycle(level, found, false, carried,
                runningChannel != null ? runningChannel : foundChannel,
                runningMode != null ? runningMode : foundMode);
    }

    /** 当前周期尚未交付的产物与新燃料产物是否都能放进输出仓。 */
    private boolean generatorPendingOutputsAllow(GPMatchedRecipe candidate) {
        if (this.voidOutput) {
            return true;
        }
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (GPRecipeStack product : this.activeProducts) {
            if (product.kind() == GPRecipeStackKind.ITEM) {
                ItemStack stack = product.toItemStack();
                if (!stack.isEmpty()) {
                    items.add(stack);
                }
            } else if (product.kind() == GPRecipeStackKind.FLUID) {
                FluidStack stack = product.toFluidStack();
                if (!stack.isEmpty()) {
                    fluids.add(stack);
                }
            }
        }
        items.addAll(candidate.itemOutputs());
        fluids.addAll(candidate.fluidOutputs());
        GPMatchedRecipe combined = new GPMatchedRecipe(candidate.recipe(),
                candidate.itemInputs(), candidate.fluidInputs(),
                mergeItems(items), mergeFluids(fluids),
                candidate.processingTime(), candidate.energyPerTick());
        return canOutput(combined);
    }

    /**
     * 燃料热值不足 1 秒输出功时，一次燃烧多份同种燃料补足缓存。
     *
     * <p>启动新周期时按总缓存严格高于 1 秒输出功计算；运行中缓存低于 1 秒而补足时，
     * 一次尽量额外填补一份等于 1 秒输出功的热值，随后由外层循环继续检测，直到缓存
     * 高于 1 秒输出功或燃料 / 输出仓空间不足。份数仍受现有燃料数量与输出仓空间限制；
     * 动力仓只要求能接收 1 tick 输出，因为热量先进入缓存。</p>
     */
    private int generatorFuelCopies(GPMatchedRecipe recipe, long fuelValue, int power, long carriedBuffer) {
        long oneSecondOutput = (long) power * 20L;
        long target = carriedBuffer > 0L
                ? carriedBuffer + oneSecondOutput
                : oneSecondOutput + 1L;
        if (carriedBuffer + fuelValue >= target) {
            return 1;
        }
        long deficit = target - carriedBuffer;
        long needed = (deficit - 1L) / fuelValue + 1L;
        int wanted = (int) Math.min(Integer.MAX_VALUE, needed);
        this.runCopies = 1;
        return Math.max(1, maxFeasibleMultiplier(recipe, wanted));
    }

    /** 把一次燃料周期缩放为多份同种燃料的消耗与输出。 */
    private GPMatchedRecipe scaleGeneratorRecipe(GPMatchedRecipe recipe, int copies) {
        List<ItemStack> inputs = mergeItems(scaleItems(recipe.itemInputs(), copies));
        List<FluidStack> fluidInputs = mergeFluids(scaleFluids(recipe.fluidInputs(), copies));
        List<ItemStack> outputs = mergeItems(scaleItems(recipe.itemOutputs(), copies));
        List<FluidStack> fluidOutputs = mergeFluids(scaleFluids(recipe.fluidOutputs(), copies));
        return new GPMatchedRecipe(recipe.recipe(), inputs, fluidInputs, outputs, fluidOutputs,
                recipe.processingTime(), recipe.energyPerTick());
    }

    private int generatorRatedPower() {
        GPPortBinding dynamoPort = generatorDynamoPort();
        return dynamoPort == null ? 0 : generatorPowerPerTick(dynamoPort.tier());
    }

    @Nullable
    private GPPortBinding generatorDynamoPort() {
        if (this.structure == null) {
            return null;
        }
        for (GPPortBinding port : this.structure.getPorts()) {
            if (isGeneratorEnergyOutlet(port)) {
                return port;
            }
        }
        return null;
    }

    /**
     * 这个输出端口是否作为产能机器的能量出口。
     *
     * <p>专用动力仓总是；通用总成只有开启"参与频道能源"时才算，关闭后它只承接物品与流体，
     * 不再被本机当作能量出口。</p>
     */
    protected boolean isGeneratorEnergyOutlet(GPPortBinding port) {
        if (port.mode() != GPPortMode.OUTPUT) {
            return false;
        }
        if (port.kind() == GPPortKind.ENERGY) {
            return true;
        }
        if (port.kind() != GPPortKind.GENERAL) {
            return false;
        }
        if (this.level == null
                || !(this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity)) {
            return true;
        }
        return entity.joinsEnergyChannel();
    }

    /**
     * 当前频道组里可用的动力仓；关掉开关、频道不匹配或已不存在的动力仓都不参与输出。
     */
    @Nullable
    private IEnergyStorage generatorActiveDynamoStorage() {
        GPPortBinding port = generatorDynamoPort();
        if (port == null || this.level == null) {
            return null;
        }
        if (!portJoins(port, effectiveChannel())) {
            return null;
        }
        if (this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
            if (!entity.isEnabled()) {
                return null;
            }
            return entity.energyStorage();
        }
        return null;
    }

    /**
     * 完成的配方其产物能否交付出去。
     *
     * <p>只按输出端口判定。基类版本还会算上自己的内部输出缓冲，而本机已不存在该缓冲，
     * 依赖它会让合成在无处安放结果的情况下启动。</p>
     *
     * <p>打开"销毁多余"时这里总回答是：端口装不下的东西在交付时被销毁，
     * 于是满输出变成吞吐决策而不是卡死。</p>
     */
    protected boolean canOutput(GPMatchedRecipe recipe) {
        if (this.voidOutput) {
            return true;
        }
        if (this.structure == null) {
            return false;
        }

        List<ItemStack> items = recipe.itemOutputs();
        List<FluidStack> fluids = recipe.fluidOutputs();
        // 每个输出处理器一次性拿到整份产物列表，而不是逐个单独询问。这正是溢出机制生效的原因：
        // 第一个仓放不下的产物会去试下一个。逐个询问会拒绝一次两个仓合起来显然装得下的合成。
        List<IItemHandler> itemHandlers = new ArrayList<>();
        List<IFluidHandler> fluidHandlers = new ArrayList<>();
        for (GPPortBinding port : sortedPorts()) {
            if (port.isInput()) {
                continue;
            }
            if (port.kind() == GPPortKind.ITEM || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.ITEM.capability(this.level, port.pos());
                }
                if (capability instanceof IItemHandler handler) {
                    itemHandlers.add(handler);
                }
            }
            if (port.kind() == GPPortKind.FLUID || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.FLUID.capability(this.level, port.pos());
                }
                if (capability instanceof IFluidHandler handler) {
                    fluidHandlers.add(handler);
                }
            }
        }
        // 物品有一个已能跨多个仓的列表重载；流体没有，因此这里按交付时同样的方式模拟溢出。
        // 无论如何，回答的问题是"所有东西是否有地方放"，而不是"是否装得进一个仓"。
        boolean itemsFit = GPRecipeMatcher.canInsertItems(items, itemHandlers);
        boolean fluidsFit = fitsFluids(fluidHandlers, fluids);
        if (!itemsFit || !fluidsFit) {
            return false;
        }
        // 另外两类在基类视野中没有处理器，因此直接向端口询问空余。
        // 少了这一步，装满的要素或化学品仓会让合成启动，然后丢掉那部分产物。
        return typedOutputsFit(recipe);
    }

    /**
     * 输出端口是否有空间容纳配方的要素与化学品。
     *
     * <p>问法是"现有内容加上产物是否仍装得下"，与物品和流体检查回答的是同一个问题。
     * 端口自身的堆放规则决定第二种能否进入同一罐，因此这里依赖存储实现而不是重新实现它。</p>
     */
    private boolean typedOutputsFit(GPMatchedRecipe matched) {
        if (this.level == null || !(matched.recipe() instanceof GPRecipe reaction)) {
            return true;
        }
        // 记录在此前的一切——并行、以及适用时的批次——之后已经缩放，
        // 因此数字直接读自记录的份数，而不在这里再乘一次。
        int multiplier = copiesOf(matched);
        for (GPRecipeStack product : reaction.outputs()) {
            if (product.kind() != GPRecipeStackKind.ESSENTIA
                    && product.kind() != GPRecipeStackKind.CHEMICAL) {
                continue;
            }
            long remaining = product.amount() * multiplier;
            for (AbstractGPPortBE stored : typedPorts(false)) {
                if (remaining <= 0) {
                    break;
                }
                if (product.kind() == GPRecipeStackKind.ESSENTIA
                        && stored.kind().holdsEssentia()) {
                    remaining -= GPPortStorages.essentiaRoom(
                            stored.essentiaStorage(), product.id(), remaining);
                } else if (product.kind() == GPRecipeStackKind.CHEMICAL
                        && stored.kind().holdsChemical()) {
                    remaining -= GPPortStorages.chemicalRoom(
                            stored.chemicalStorage(), product.id(), remaining);
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 正在进行的合成每 tick 实际抽取的能量，已含其超频。
     *
     * <p>这是机器真正被计费的数值，而不是配方编写的成本：两级超频的合成按基础速率的十六倍付费，
     * 引用基础值的提示在每次超频运行上都会差这个倍数。没有运行时为 0。</p>
     */
    public BigInteger activePowerDraw() {
        if (isGenerator()) {
            if (this.activeRecipe == null) {
                return BigInteger.ZERO;
            }
            GPPortBinding dynamo = generatorDynamoPort();
            int power = dynamo == null ? 0 : generatorPowerPerTick(dynamo.tier());
            return BigInteger.valueOf(Math.max(0, power));
        }
        if (this.activeRecipe == null) {
            return BigInteger.ZERO;
        }
        // 用精确的并行/批次账单，而不是记录里的 int：否则巨型合成会按被截断的倍数计费。
        return overclockedCost(this.runCost, this.activeOverclock);
    }

    private void completeRecipe() {
        GPMatchedRecipe finished = this.activeRecipe;
        this.progress = 0;
        this.maxProgress = 0;
        this.activeRecipe = null;
        // 与合成一同清空：applyOverclock 会读 runCost 重建账单，
        // 残留的数字会按本次速率给下一次合成（可能是另一条配方）定价。
        this.runCost = BigInteger.ZERO;
        this.lastRecipeSearchVersion = -1;
        this.lastInputSignature = Integer.MIN_VALUE;

        // 抽取结果与份数在交付时仍需要：productsOf 按 runCopies 缩放交付列表并按抽取过滤。
        // 两者只在之后才清空，使合成恰好交出它抽到的、以其运行规模计的东西。
        if (finished != null) {
            deliver(deliveredItemOutputs(finished), deliveredFluidOutputs(finished));
            deliverTyped(typedOutputsOf(finished));
        }
        this.runCopies = 1;
        clearRollState();
        this.setChanged();
        syncToClient();
        // 机器关闭期间完成的批次必须立刻去掉运行外观。
        applyRunningState();
        // 合成结束，没有组再拥有这台机器，下一次搜索可以自由选择匹配的那一组。
        this.activeChannel = null;
        this.activeMode = null;
        this.selectedChannel = null;
        setChannelsLocked(false);
        // 一旦没有东西在运行，界面就不再列出产物。
        this.activeProducts = List.of();
        this.activeProcessingTime = 0;
        this.fuelBufferTotalValue = 0L;
        broadcastProducts();
    }

    /**
     * 重新挂接世界存档时正在运行的合成。
     *
     * <p>输入在它开始时已被取走，因此载入时丢弃会白白毁掉它们——这正是此处要解决的抱怨。
     * 配方按 id 查找：如果数据包在世界关闭期间删除了它，则无可恢复，机器只是重新开始。</p>
     *
     * <p>进度被钳制到存储的时长，而该时长也不被盲目信任：比配方自身更长的陈旧时长会被配方值替换，
     * 使手工编辑过的存档无法让一次合成永远跑不完。</p>
     */
    private void resumePendingRecipe(Level level) {
        if (this.pendingRecipe == null) {
            return;
        }
        // 已有东西占有这台机器——绝不用陈旧的合成覆盖正在运行的合成。
        if (this.activeRecipe != null) {
            this.pendingRecipe = null;
            return;
        }

        ResourceLocation wanted = this.pendingRecipe;
        GPRecipe found = this.resolveRecipe(level, wanted);
        if (found == null) {
            // 有意不清除。载入在配方管理器可能尚未同步时就返回实体，
            // 因此此处的空结果意味着"再问一次"，而不是"配方没了"——
            // 在第一个 tick 就放弃会让每次重载都丢掉合成。
            if (++this.resumeAttempts < RESUME_ATTEMPTS) {
                return;
            }
            this.pendingRecipe = null;
            this.pendingProgress = 0;
            this.pendingLength = 0;
            this.pendingCopies = 1;
            return;
        }

        this.pendingRecipe = null;
        this.resumeAttempts = 0;

        GPMatchedRecipe resumed = GPMatchedRecipe.of(found);
        int length = resumed.processingTime();
        // 存储的时长只在配方认可它的范围内被信任：产生它的超频可能已不可达，
        // 而更长的运行将永远不会结束。
        this.maxProgress = Math.max(1, Math.min(this.pendingLength,
                overclockedLength(tieredLength(length), Math.max(0, this.activeOverclock))));
        this.progress = Math.max(0, Math.min(this.pendingProgress, this.maxProgress));
        this.activeRecipe = resumed;
        // 计费由 runCost 驱动，而这条路径从配方定义重建记录，配方定义并不知道当时运行了多少份，
        // 因此两个数字都从存档恢复。把 runCost 留在零会让合成免费恢复。
        this.runCopies = Math.max(1, this.pendingCopies);
        // 抽取结果按存档原样回来。若配方此后失去了概率，也就没有存档的抽取，
        // 两者都保持 null，运行表现与无条件的合成相同。
        this.rolledInputs = this.pendingRolledInputs;
        this.rolledOutputs = this.pendingRolledOutputs;
        this.rolledByExpectation = this.pendingRolledByExpectation;
        this.pendingRolledInputs = null;
        this.pendingRolledOutputs = null;
        this.runCost = BigInteger.valueOf(resumed.energyPerTick())
                .multiply(BigInteger.valueOf(this.runCopies));
        // 在第一个 tick 运行之前固定，否则恢复的合成会按机器上所有端口计费，
        // 而不是按它匹配时的那一批。
        this.activeChannel = this.pendingChannel;
        this.activeMode = this.pendingMode;
        this.selectedChannel = this.pendingChannel;
        this.selectedMode = this.pendingMode;
        this.pendingChannel = null;
        this.pendingMode = null;
        this.activeProducts = productsOf(resumed);
        this.activeProcessingTime = resumed.processingTime();
        this.pendingProgress = 0;
        this.pendingLength = 0;
        this.pendingCopies = 1;
        // 合成重新占有端口，因此它们的频道按原样冻结。
        setChannelsLocked(true);
        this.setChanged();
        syncToClient();
        applyRunningState();
        broadcastProducts();
    }

    /**
     * 找到本机可启动的配方，遵循配方锁定与频道组。
     *
     * <p>逐组尝试，第一组给出匹配者胜出：此后机器只在该组上运行，能源与端口皆然，直到合成结束。
     * 正是这种顺序让一台机器承载多条独立产线，频道 {@code 5} 的端口会在频道 {@code 1} 的配方运行时保持空闲。</p>
     *
     * <p>通配端口加入每一组，因此通配组最后尝试：它只由通配端口组成，是其他所有组的子集，
     * 只能在没有更窄的组匹配时匹配。它仍会被尝试，因为全通配的机器别无他组。</p>
     */
    @Nullable
    private GPMatchedRecipe findLockedRecipe(Level level) {
        this.refusedForCost = false;
        this.refusedCost = 0;
        for (int channel : channelGroups()) {
            this.selectedChannel = channel;
            // 组内端口有排序，模式按同一排序尝试：最重要端口的模式先试，然后下一个，依此类推。
            // 没有结果的模式直接让给下面那个。
            for (int mode : modeOrder()) {
                this.selectedMode = mode;
                GPMatchedRecipe found = matchOneGroup(level);
                if (found != null) {
                    return found;
                }
            }
        }
        this.selectedChannel = null;
        this.selectedMode = null;
        return null;
    }

    /**
     * 单个组的一次尝试：有锁定的配方就用它，否则做完整搜索。
     */
    @Nullable
    private GPMatchedRecipe matchOneGroup(Level level) {
        if (!this.lockRecipe || this.lockedRecipeId == null) {
            return findRecipeForMode(level);
        }

        GPRecipe recipe = this.resolveRecipe(level, this.lockedRecipeId);
        if (recipe == null) {
            return null;
        }
        if (recipe instanceof GPCoalGeneratorRecipe fuelRecipe && fuelRecipe.fuelValue() <= 0L) {
            return null;
        }
        // 锁定的配方仍须属于正在尝试的模式：锁定指的是某条配方，
        // 而不是忽略组成它的那些端口的许可。
        if (!modeAccepts(this.selectedMode, recipe.mode())) {
            return null;
        }
        // 锁定指的是某条配方，而不是允许透支端口已不再拥有的预算——
        // 拆掉能源仓的玩家不得继续运行原来那条更贵的配方。
        if (!withinEnergyBudget(recipe.getEnergyPerTick())) {
            return null;
        }

        // 直接问配方本身：GPMatchedRecipe 只知道构建时取的普通 ItemStack 快照，
        // 因此对 "any_components" 配方的锁定将永远无法重新校验。
        GPRecipeInput input = createRecipeInput();
        if (!recipe.matches(input, level)) {
            return null;
        }
        GPMatchedRecipe matched = GPMatchedRecipe.of(recipe);
        if (!typedInputsAvailable(recipe, 1)
                || !generatorGroupStartFeasible(matched)) {
            return null;
        }
        return matched;
    }

    /**
     * 端口里是否有配方所需的要素与化学品。
     *
     * @param multiplier 一次运行合并了多少次合成
     */
    private boolean typedInputsAvailable(GPRecipe reaction, int multiplier) {
        if (this.level == null) {
            return false;
        }
        for (GPRecipeStack input : reaction.inputs()) {
            if (input.kind() != GPRecipeStackKind.ESSENTIA
                    && input.kind() != GPRecipeStackKind.CHEMICAL) {
                continue;
            }
            long needed = input.amount() * multiplier;
            long held = 0L;
            for (AbstractGPPortBE stored : typedPorts(true)) {
                if (input.kind() == GPRecipeStackKind.ESSENTIA
                        && stored.kind().holdsEssentia()) {
                    held += GPPortStorages.essentiaAmount(stored.essentiaStorage(), input.id());
                } else if (input.kind() == GPRecipeStackKind.CHEMICAL
                        && stored.kind().holdsChemical()) {
                    held += GPPortStorages.chemicalAmount(stored.chemicalStorage(), input.id());
                }
            }
            if (held < needed) {
                return false;
            }
        }
        return true;
    }

    /**
     * 搜索适用的配方类型，跳过当前模式无法服务的配方。
     *
     * <p>基类的搜索遍历所有配方并在第一个与端口匹配者处停止。加入模式过滤后这个遍历必须是自己的：
     * 配方列表相同，但候选只有 {@link #modeAccepts} 允许时才会被尝试。
     * 每个候选都被要求自校验，因此逐条目的组件规则能挺过搜索。</p>
     */
    @Nullable
    private GPMatchedRecipe findRecipeForMode(Level level) {
        GPRecipeInput input = createRecipeInput();
        if (input.isEmpty()) {
            return null;
        }

        // 两遍而不是一遍。通配配方在每种模式下都合法，单遍会让通配候选仅凭在配方列表中位置靠前而胜出
        // ——模式"检查过"却从未真正被优先。改为按特指程度排序尝试：
        // 先试为当前模式写的配方，只有它们全部失败后才试通配配方。
        Integer mode = this.selectedMode;
        if (mode == null || mode == GPPortChannels.WILDCARD) {
            // 通配端口服务所有模式：默认端口（mode 0）就该能跑任何配方，
            // 而不是只能跑 mode 0 的配方。
            return matchRecipesOfMode(level, input, null, true);
        }
        GPMatchedRecipe exact = matchRecipesOfMode(level, input, mode, false);
        if (exact != null) {
            return exact;
        }
        return matchRecipesOfMode(level, input, GPPortChannels.WILDCARD, false);
    }

    /**
     * 搜索某一种模式或所有模式的配方。
     *
     * @param wanted  要接受的精确模式；{@code anyMode} 置位时为 {@code null}
     * @param anyMode 是否完全跳过模式过滤
     */
    @Nullable
    private GPMatchedRecipe matchRecipesOfMode(
            Level level, GPRecipeInput input, @Nullable Integer wanted, boolean anyMode) {
        for (RecipeType<GPRecipe> type : recipeTypes()) {
            for (RecipeHolder<GPRecipe> holder : level.getRecipeManager()
                    .getAllRecipesFor(type)) {
                GPMatchedRecipe matched = matchCandidate(
                        level, input, holder.value(), wanted, anyMode);
                if (matched != null) {
                    return matched;
                }
            }
        }
        for (GPRecipe recipe : extraRecipes(level, input)) {
            GPMatchedRecipe matched = matchCandidate(level, input, recipe, wanted, anyMode);
            if (matched != null) {
                return matched;
            }
        }
        return null;
    }

    /**
     * 某一台机器在配方管理器之外额外提供的候选配方。
     *
     * <p>燃煤发电机用它把任意熔炉燃料动态生成成配方；基类没有额外候选。</p>
     */
    protected List<GPRecipe> extraRecipes(Level level, GPRecipeInput input) {
        return List.of();
    }

    /** 校验单个候选配方，并按搜索过程的要求记录被能量预算拒绝的情况。 */
    @Nullable
    private GPMatchedRecipe matchCandidate(Level level, GPRecipeInput input, GPRecipe recipe,
                                           @Nullable Integer wanted, boolean anyMode) {
        if (!anyMode && (wanted == null || recipe.mode() != wanted)) {
            return null;
        }
        if (recipe instanceof GPCoalGeneratorRecipe fuelRecipe && fuelRecipe.fuelValue() <= 0L) {
            return null;
        }
        // 端口供不起电的配方根本不是候选。在此检查而不是在启动时检查，
        // 使搜索略过它并找到机器真正能运行的东西。
        if (!withinEnergyBudget(recipe.getEnergyPerTick())) {
            // 记下来，好让状态行说明为何没启动。此处被跳过的配方，
            // 否则与"根本没有配方"无法区分。
            this.refusedForCost = true;
            // 零同时表示"还没记录"，因此第一个被拒者直接胜出。
            this.refusedCost = this.refusedCost == 0
                    ? recipe.getEnergyPerTick()
                    : Math.min(this.refusedCost, recipe.getEnergyPerTick());
            return null;
        }
        if (!recipe.matches(input, level)) {
            return null;
        }
        // 物品和流体在上一行已经查过，但配方还可能要求要素或化学品，而基类的匹配器
        // 只认前两者。漏掉这一句，端口里没有要素时配方照样会开始，然后在
        // consumeTypedInputs 里找不到货、静默跳过，最后把成品交出来 —— 表现就是
        // 「机器忽略了要素把配方跑完」。这里和 matchOneGroup 必须用同一个判据。
        if (!typedInputsAvailable(recipe, 1)) {
            return null;
        }
        GPMatchedRecipe matched = GPMatchedRecipe.of(recipe);
        if (!generatorGroupStartFeasible(matched)) {
            return null;
        }
        return matched;
    }

    /**
     * 在 {@code mode} 为当前尝试的模式时，某配方的模式是否可用。
     *
     * <p>此处两个通配相遇。标为模式 {@code 0} 的配方服务所有模式，而 {@code 0} 模式本身即"任意"：
     * 因此通配配方能在任何模式下运行，通配模式也接受任何配方。{@code null} 模式表示完全没有过滤。</p>
     */
    private static boolean modeAccepts(@Nullable Integer mode, int recipeMode) {
        if (mode == null || mode == GPPortChannels.WILDCARD) {
            return true;
        }
        return recipeMode == GPPortChannels.WILDCARD || recipeMode == mode;
    }

    /**
     * 按 id 查找配方；默认只在配方管理器里查找。
     *
     * <p>动态生成配方的机器（如燃煤发电机）可以覆盖它，用同一个 id 还原配方实例。</p>
     */
    @Nullable
    protected GPRecipe resolveRecipe(Level level, ResourceLocation id) {
        RecipeHolder<?> holder = level.getRecipeManager().byKey(id).orElse(null);
        return holder != null && holder.value() instanceof GPRecipe recipe ? recipe : null;
    }

    /**
     * 已匹配配方的 id，管理器不认识它时为 {@code null}。
     */
    @Nullable
    protected ResourceLocation recipeIdOf(GPMatchedRecipe matched) {
        // 这里的身份比较是安全的：管理器对每条配方只持有一个实例直到下次重载，
        // 而重载也清掉了旧实例的锁定意义。
        if (this.level != null) {
            for (RecipeType<GPRecipe> type : recipeTypes()) {
                for (RecipeHolder<GPRecipe> holder : this.level.getRecipeManager()
                        .getAllRecipesFor(type)) {
                    if (holder.value() == matched.recipe()) {
                        return holder.id();
                    }
                }
            }
        }
        return null;
    }

    /**
     * 反应可用的能量来源：生效组的端口。
     *
     * <p>按频道过滤，理由与物品和流体处理器相同：频道 {@code 5} 的能源端口不得为频道 {@code 1} 的配方供电。
     * 基类的实现在遍历每个能源输入端口时不问它属于哪条线，因此它报告的合计——
     * 以及 {@code consumeEnergy} 抽取的电量——必须改从本列表得出。</p>
     *
     * <p>总成是否计入只由它自己的开关决定，别无其他：把它留在形状里并打开的玩家就是要它供电，
     * 无论旁边还放了什么。每次调用时读取而不缓存，因为开关与频道字段随时可能变化。</p>
     */
    public List<IEnergyStorage> getEnergyInputHandlers() {
        List<IEnergyStorage> handlers = new ArrayList<>();
        if (this.level == null || this.structure == null) {
            return handlers;
        }
        for (GPPortBinding port : sortedPorts()) {
            if (!port.isInput()) {
                continue;
            }
            // 通用总成也参与能源频道：它同时提供物品/流体/能源，是玩家只用一块仓室就能供电的路径。
            if (port.kind() != GPPortKind.ENERGY && port.kind() != GPPortKind.GENERAL) {
                continue;
            }
            if (this.level.getBlockEntity(port.pos()) instanceof AbstractGPPortBE entity) {
                // 只计输入方向的端口：总成的输出半边也带能量仓，它不是电源。
                if (entity.mode() != GPPortMode.INPUT) {
                    continue;
                }
                if (entity.kind() == GPPortKind.GENERAL && !entity.joinsEnergyChannel()) {
                    // 被从供电路径中关掉：该部件仍能保存与传递内容，
                    // 只是不为这条线贡献电力。
                    continue;
                }
                IEnergyStorage handler = entity.energyStorage();
                if (handler != null) {
                    handlers.add(handler);
                }
            }
        }
        return handlers;
    }

    /**
     * 反应可用的物品来源：仅端口，绝不含内部缓冲。
     *
     * <p>基类的实现把自己的物品缓冲放在首位再接上端口。该缓冲由 {@code tickPorts} 从端口灌入，
     * 再由合成取走，把简单的"给机器喂料"变成了带自身容量与自身内容副本的两段倒腾。
     * 它还隐藏了数量真正的来源，使合成可以基于玩家本 tick 从未放进端口的缓冲物品启动。</p>
     *
     * <p>本机把所有东西存在端口里：玩家放进输入仓的就是配方看到的，
     * 产出的东西直接推入输出仓。缓冲保留但不使用，因为该字段属于基类且其自身代码仍会触碰它。</p>
     */
    public List<IItemHandler> getItemInputHandlers() {
        List<IItemHandler> handlers = new ArrayList<>();
        if (this.level == null || this.structure == null) {
            return handlers;
        }
        for (GPPortBinding port : sortedPorts()) {
            if (!port.isInput()
                    || (port.kind() != GPPortKind.ITEM && port.kind() != GPPortKind.GENERAL)) {
                continue;
            }
            Object capability = GPPortKind.ITEM.capability(this.level, port.pos());
            if (capability instanceof IItemHandler handler) {
                handlers.add(handler);
            }
        }
        return handlers;
    }

    /**
     * 反应可用的流体来源：同样仅端口，理由同上。
     */
    public List<IFluidHandler> getFluidInputHandlers() {
        List<IFluidHandler> handlers = new ArrayList<>();
        if (this.level == null || this.structure == null) {
            return handlers;
        }
        for (GPPortBinding port : sortedPorts()) {
            if (!port.isInput()
                    || (port.kind() != GPPortKind.FLUID && port.kind() != GPPortKind.GENERAL)) {
                continue;
            }
            Object capability = GPPortKind.FLUID.capability(this.level, port.pos());
            if (capability instanceof IFluidHandler handler) {
                handlers.add(handler);
            }
        }
        return handlers;
    }

    /**
     * 抽取一次开始时各条目的概率，并在整个合成期间保留结果。
     *
     * <p>在取走输入之前立即调用，使取用的数量与消耗的数量出自同一次抽取。
     * 抽取在所有份数之间共享：十份的批次要么消耗十份量的某条目，要么一点都不消耗，
     * 这使稀有产物在批次下仍然稀有，而不是变成几乎必然。</p>
     *
     * <p>份数超过 {@link #batchExpectationThreshold()} 后这种约定不再合理：
     * 少量稀有条目会在一次抛硬币中全部到齐或全部消失，而运行的量已大到玩家看的是总量而非结果。
     * 这样的运行改按期望值结算，保留平均值而去掉噪声。那些用量已包含份数，
     * 因此会置上 {@link #rolledByExpectation} 并让 {@link #copiesOf} 停止缩放它们。</p>
     *
     * <p>只有本模组自己的反应带概率，其他情况清空字段并照旧行为。</p>
     */
    private void rollChances(GPMatchedRecipe recipe) {
        // 先清空：这里决定运行是否按结算处理，上一次合成残留的标志不能成为答案。
        this.rolledByExpectation = false;
        if (!(recipe.recipe() instanceof GPRecipe reaction)) {
            this.rolledInputs = null;
            this.rolledOutputs = null;
            return;
        }
        int copies = copiesOf(recipe);
        RandomSource random = this.level == null
                ? RandomSource.create()
                : this.level.getRandom();
        if (copies > batchExpectationThreshold()) {
            // 每个期望值的整数部分必然发生，只抽取剩余的小数部分，
            // 因此期望不足一个单位的产物仍会偶尔出现，而不是永远不出现。
            this.rolledInputs = GPRecipeRoll.settledInputs(reaction.inputs(), copies, random);
            this.rolledOutputs = GPRecipeRoll.settledOutputs(reaction.outputs(), copies, random);
            this.rolledByExpectation = true;
            return;
        }

        this.rolledInputs = GPRecipeRoll.consumed(reaction.inputs(), random);
        this.rolledOutputs = GPRecipeRoll.produced(reaction.outputs(), random);
        this.rolledByExpectation = false;
    }

    /**
     * 一次运行实际取走的输入；尚未掷点时为配方编写的完整列表。
     */
    private List<GPRecipeStack> consumedInputsOf(GPRecipe reaction) {
        return this.rolledInputs == null ? reaction.inputs() : this.rolledInputs;
    }

    /**
     * 一次运行实际产出的输出；尚未掷点时为配方编写的完整列表。
     */
    private List<GPRecipeStack> producedOutputsOf(GPRecipe reaction) {
        return this.rolledOutputs == null ? reaction.outputs() : this.rolledOutputs;
    }

    /**
     * 从端口移除已完成配方的输入。
     *
     * <p>在完成时调用而不是开始时调用，因此被中断的合成不产生代价。正常游玩中这里不会失败——
     * 合成开始时已匹配过同样的数量，其间端口只被读取——但仍尊重匹配器的返回值，
     * 使部分移除绝不会与完整交付配对。</p>
     *
     * <p>带概率的条目从本次运行的抽取结果取用，而不是从配方取：抽输的条目仍在端口里但不会被取走，
     * 这正是让 {@code 0} 概率的原料表现为催化剂的原因。</p>
     */
    private void consumeInputs(GPMatchedRecipe recipe) {
        if (this.level == null || this.structure == null) {
            return;
        }

        // 物品与流体保留其编写的列表；概率过滤在下面按类别施加。
        // 若在此构造过滤后的副本，会改变端口侧辅助方法所见的内容，使四类对"哪些条目存活"产生分歧。
        if (!consumeItems(recipe, getItemInputHandlers())) {
            return;
        }
        GPRecipeMatcher.consumeFluids(scaledFluidInputs(recipe), getFluidInputHandlers());
        consumeTypedInputs(recipe);
    }

    /**
     * 本次运行取走的流体输入，已过概率过滤。
     *
     * <p>基类的路径接受一个普通列表，因此存活的条目还要展开回流体栈并按运行份数缩放，
     * 正如记录自己的列表本会经历的那样。</p>
     */
    private List<FluidStack> scaledFluidInputs(GPMatchedRecipe recipe) {
        if (!(recipe.recipe() instanceof GPRecipe reaction) || this.rolledInputs == null) {
            return recipe.fluidInputs();
        }
        int copies = copiesOf(recipe);
        List<FluidStack> fluids = new ArrayList<>();
        for (GPRecipeStack entry : consumedInputsOf(reaction)) {
            if (entry.kind() != GPRecipeStackKind.FLUID) {
                continue;
            }
            FluidStack stack = entry.toFluidStack();
            if (stack.isEmpty()) {
                continue;
            }
            stack.setAmount((int) Math.min(Integer.MAX_VALUE, entry.amount() * copies));
            fluids.add(stack);
        }
        return fluids;
    }

    /**
     * 从端口取走配方的物品输入，遵循每个条目的组件规则。
     *
     * <p>遍历处理器两次：先做计划决定每个槽出多少单位，再实际执行抽取。
     * 按快照做计划而不是边抽边算，避免最后一个条目不够时留下一个取了一半的合成。</p>
     */
    private boolean consumeItems(GPMatchedRecipe recipe, List<IItemHandler> handlers) {
        List<ItemStack> pool = new ArrayList<>();
        for (IItemHandler handler : handlers) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                pool.add(handler.getStackInSlot(slot));
            }
        }

        int[] plan = GPRecipeMatcher.plan(consumedItemInputs(recipe),
                copiesOf(recipe), pool);
        if (plan == null) {
            return false;
        }

        int flat = 0;
        for (IItemHandler handler : handlers) {
            for (int slot = 0; slot < handler.getSlots(); slot++, flat++) {
                if (plan[flat] <= 0) {
                    continue;
                }
                handler.extractItem(slot, plan[flat], false);
            }
        }
        return true;
    }

    /**
     * 本机自己的、能存放要素或化学品的端口，按交付遵循的顺序排列。
     *
     * <p>从布局遍历而不是从基类的端口列表：那个列表只含基类认识的种类，
     * 而这些端口是本模组自己的方块。这也与 {@link #applyCasingToPorts} 用的是同一次遍历，
     * 因此显示本机机壳的端口正是其产物可以抵达的端口。</p>
     *
     * @param input {@code true} 表示向机器供料的端口，{@code false} 表示接收产物的端口
     */
    private List<AbstractGPPortBE> typedPorts(boolean input) {
        if (this.level == null || this.structure == null) {
            return List.of();
        }
        List<AbstractGPPortBE> ports = new ArrayList<>();
        for (BlockPos pos : shapeCells()) {
            if (!(this.level.getBlockEntity(pos) instanceof AbstractGPPortBE port)) {
                continue;
            }
            if (port.kind() != GPPortKind.ESSENTIA && port.kind() != GPPortKind.CHEMICAL
                    && port.kind() != GPPortKind.GENERAL) {
                continue;
            }
            if ((port.mode() == GPPortMode.INPUT) != input) {
                continue;
            }
            ports.add(port);
        }
        return ports;
    }

    /**
     * 移除合成匹配时用掉的要素与化学品。
     *
     * <p>基类的输入只携带物品与流体，因此这两类从端口自己的存储中取用。
     * 用量在合成开始时已经检查过，与物品完全一样，因此正常游玩中不会不够。</p>
     */
    private void consumeTypedInputs(GPMatchedRecipe recipe) {
        if (this.level == null || !(recipe.recipe() instanceof GPRecipe reaction)) {
            return;
        }
        int multiplier = copiesOf(recipe);
        for (GPRecipeStack input : consumedInputsOf(reaction)) {
            if (input.kind() != GPRecipeStackKind.ESSENTIA
                    && input.kind() != GPRecipeStackKind.CHEMICAL) {
                continue;
            }
            long remaining = input.amount() * multiplier;
            for (AbstractGPPortBE stored : typedPorts(true)) {
                if (remaining <= 0) {
                    break;
                }
                if (input.kind() == GPRecipeStackKind.ESSENTIA
                        && stored.kind().holdsEssentia()) {
                    remaining -= GPPortStorages.takeEssentia(
                            stored.essentiaStorage(), input.id(), remaining);
                } else if (input.kind() == GPRecipeStackKind.CHEMICAL
                        && stored.kind().holdsChemical()) {
                    remaining -= GPPortStorages.takeChemical(
                            stored.chemicalStorage(), input.id(), remaining);
                }
            }
        }
    }

    /**
     * 把产物交给输出端口。
     *
     * <p>没有可退回的缓冲，因此容量完全由端口决定——这正是让装满的输出端口真正停止机器，
     * 而不是悄悄填充其背后一个看不见的罐的原因。</p>
     */
    private void deliver(List<ItemStack> items, List<FluidStack> fluids) {
        if (this.structure == null) {
            return;
        }

        // 与容量检查同样的形状：每个仓都拿到整份列表，于是产物溢出到下一个仓，
        // 而不是把第一个装满然后倒掉其余。检查与交付必须在此一致，否则通过的合成仍会丢产物。
        List<IItemHandler> itemHandlers = new ArrayList<>();
        List<IFluidHandler> fluidHandlers = new ArrayList<>();
        for (GPPortBinding port : sortedPorts()) {
            if (port.isInput()) {
                continue;
            }
            if (port.kind() == GPPortKind.ITEM || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.ITEM.capability(this.level, port.pos());
                }
                if (capability instanceof IItemHandler handler) {
                    itemHandlers.add(handler);
                }
            }
            if (port.kind() == GPPortKind.FLUID || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.FLUID.capability(this.level, port.pos());
                }
                if (capability instanceof IFluidHandler handler) {
                    fluidHandlers.add(handler);
                }
            }
        }
        // 插入没有列表重载，因此逐个填充仓，装不下的部分继续传给下一个。
        // 顺序与容量检查相同，这正是要点：通过的合成绝不能在此悄悄丢掉产物。
        List<ItemStack> remainingItems = items;
        for (IItemHandler handler : itemHandlers) {
            if (remainingItems.isEmpty()) {
                break;
            }
            remainingItems = insertAndLeftover(handler, remainingItems);
        }
        List<FluidStack> remainingFluids = fluids;
        for (IFluidHandler handler : fluidHandlers) {
            if (remainingFluids.isEmpty()) {
                break;
            }
            remainingFluids = fillAndLeftover(handler, remainingFluids);
        }

        // 剩下的说明没地方放了；打开"销毁多余"时这正是请求的行为，
        // 未打开时合成根本不会开始。
    }

    /**
     * 把类型化产物——要素与化学品——交给输出端口。
     *
     * <p>放在 {@link #deliver} 旁边而不折进去，是因为基类的匹配配方只携带物品与流体：
     * 那两类通过它自己的处理器接口到达端口，而这两类进入端口自己的存储。
     * 在此分开处理，使本机能产出全部四类，而不需要基类知道其中两类。</p>
     *
     * <p>每个端口依次拿到整个剩余量，与物品相同的溢出规则，使装不进一个仓的产物转往下一个。</p>
     */
    private void deliverTyped(List<GPRecipeStack> products) {
        if (this.structure == null) {
            return;
        }
        for (GPRecipeStack product : products) {
            if (product.kind() != GPRecipeStackKind.ESSENTIA
                    && product.kind() != GPRecipeStackKind.CHEMICAL) {
                continue;
            }
            long remaining = product.amount();
            for (AbstractGPPortBE stored : typedPorts(false)) {
                if (remaining <= 0) {
                    break;
                }
                if (product.kind() == GPRecipeStackKind.ESSENTIA
                        && stored.kind().holdsEssentia()) {
                    remaining -= GPPortStorages.addEssentia(
                            stored.essentiaStorage(), product.id(), remaining);
                } else if (product.kind() == GPRecipeStackKind.CHEMICAL
                        && stored.kind().holdsChemical()) {
                    remaining -= GPPortStorages.addChemical(
                            stored.chemicalStorage(), product.id(), remaining);
                }
            }
        }
    }

    /**
     * 一次运行配方尽可能多份，取决于仓库能供多少电。
     *
     * <p><b>并行不是批次。</b> 批次把 N 份合并成一次更长的运行而不改变功率，
     * 因此同样的能量施在 N 倍的 tick 上。并行是<em>同时</em>运行 N 份：
     * 合成时长与一份相同，成本乘以 N。这就是它先于 {@link #batchRecipe}、也先于固定超频的原因——
     * 加成后的功率才是超频随后必须挤进去的额度。</p>
     *
     * <p>份数受三件事约束：玩家的并行上限、仓库能输出的功率（{@link #maxRecipeCost()}），
     * 以及输入与输出空间实际允许的份数。前两者在这里用算术检查，后者通过 {@link #fits} 检查，
     * 因为堆放规则与端口空间只有匹配器知道。</p>
     *
     * <p>递减而不是做除法：{@code fits} 才是倍数能到多远的权威，
     * 一台被要求 64 份的机器不该在只允许两份的配方上循环 64 次。</p>
     */
    private GPMatchedRecipe parallelRecipe(GPMatchedRecipe recipe) {
        // 先复位：最终没有并行的配方不得继承上一次合成的份数或账单。
        this.runCopies = 1;
        this.runCost = BigInteger.ZERO;

        int wanted = this.parallelLimit == ALWAYS_MAX_PARALLEL
                ? Integer.MAX_VALUE : this.parallelLimit;
        // 机器可以自行限制并行，低于玩家要求的值：高级反应釜每达到一个电压等级给四份。
        // 零表示其所属类不设上限，也就是基础反应釜。
        int machineCeiling = machineParallelCeiling();
        if (machineCeiling > 0) {
            wanted = Math.min(wanted, machineCeiling);
        }
        int affordable = affordableParallelism(recipe.energyPerTick());
        int limit = Math.min(wanted, affordable);
        if (limit <= 1) {
            return recipe;
        }

        int multiplier = Math.min(limit, maxFeasibleMultiplier(recipe, limit));
        if (multiplier <= 1) {
            return recipe;
        }

        // 与批次同样的先合并再缩放，但时长不变：各份同时运行，唯一增长的是电费账单。
        List<ItemStack> inputs = mergeItems(scaleItems(recipe.itemInputs(), multiplier));
        List<FluidStack> fluidInputs = mergeFluids(scaleFluids(recipe.fluidInputs(), multiplier));
        List<ItemStack> outputs = mergeItems(scaleItems(recipe.itemOutputs(), multiplier));
        List<FluidStack> fluidOutputs = mergeFluids(scaleFluids(recipe.fluidOutputs(), multiplier));

        // 真实账单与记录并存。基类的字段是 int，放不下大倍数；精确值既在 runCost 中（计费使用），
        // 也通过精确能量钩子放在记录本身，使其他读取配方的地方看到同一个数字。
        BigInteger cost = BigInteger.valueOf(recipe.energyPerTick())
                .multiply(BigInteger.valueOf(multiplier));
        this.runCopies = multiplier;
        this.runCost = cost;

        return new GPMatchedRecipe(recipe.recipe(), inputs,
                fluidInputs, outputs, fluidOutputs, recipe.processingTime(), saturate(cost));
    }

    /**
     * 把精确值化为 API 坚持要求的 {@code int}，饱和而不是回绕。
     */
    private static int saturate(BigInteger value) {
        if (value.compareTo(BIG_INT_MAX) >= 0) {
            return Integer.MAX_VALUE;
        }
        return Math.max(0, value.intValue());
    }

    /**
     * 能源仓一次能供多少份配方并行运行。
     *
     * <p>并行提高的是电流，不是电压：等级决定机器能运行哪些配方，而并行份数与超频一起
     * 共享同一个每 tick 功率上限 {@link #maxRecipeCost()}——单仓为标称功率的一半，
     * 两个及以上同级仓为标称功率的两倍。</p>
     */
    private int affordableParallelism(int baseCostPerTick) {
        if (baseCostPerTick <= 0) {
            return Integer.MAX_VALUE;
        }
        BigInteger budget = maxRecipeCost();
        if (budget.signum() <= 0) {
            return 1;
        }
        BigInteger copies = budget.divide(BigInteger.valueOf(baseCostPerTick));
        return copies.compareTo(BIG_INT_MAX) >= 0 ? Integer.MAX_VALUE : Math.max(1, copies.intValue());
    }

    /**
     * {@code Integer.MAX_VALUE} 的 {@code BigInteger} 形式，便于比较读得清楚。
     */
    private static final BigInteger BIG_INT_MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    /**
     * 把一段短反应放大，使一次运行至少达到配置的最小时长。
     *
     * <p>倍数取达到下限所需的最小整数，这使批次"刚好够长"而不是无谓地长。
     * 随后按机器实际允许的程度下调：手头输入与空闲输出空间都限制能合并多少次合成。
     * 这个下调正是让该功能可用的原因——一条要求一整叠输入的配方否则永远无法开始。</p>
     *
     * <p>倍数为一时配方原样返回，因此长反应与未开启批次模式的机器行为完全如旧。</p>
     *
     * <p>有意在 {@link #parallelRecipe} 之后运行：并行会放大电费而批次不会，
     * 先合并各份再乘价格，会为那些实际从未同时运行的份收费。</p>
     */
    private GPMatchedRecipe batchRecipe(GPMatchedRecipe recipe) {
        if (!this.batchMode) {
            return recipe;
        }

        int baseTime = Math.max(1, recipe.processingTime());
        int floorTicks = batchMinTicks();
        if (baseTime >= floorTicks) {
            return recipe;
        }

        int wanted = (int) Math.ceil(floorTicks / (double) baseTime);
        int multiplier = Math.min(wanted, maxFeasibleMultiplier(recipe, wanted));
        if (multiplier <= 1) {
            return recipe;
        }

        // 合并而不只是缩放：一个产出四叠同种物品的批次应表现为一个四百个的条目，
        // 否则列表、空间检查与交付都会看到一堆相同行在争抢各自的槽。
        // 类型化倍数与并行的累乘：并行的批次是 份数 x 批次，要素必须完全跟随这个数。
        this.runCopies = (int) Math.min(Integer.MAX_VALUE, (long) this.runCopies * multiplier);
        List<ItemStack> inputs = mergeItems(scaleItems(recipe.itemInputs(), multiplier));
        List<FluidStack> fluidInputs = mergeFluids(scaleFluids(recipe.fluidInputs(), multiplier));
        List<ItemStack> outputs = mergeItems(scaleItems(recipe.itemOutputs(), multiplier));
        List<FluidStack> fluidOutputs = mergeFluids(scaleFluids(recipe.fluidOutputs(), multiplier));

        // 每 tick 能量不变：运行更长，因此总成本随其增长，这正是一个更大批次应有的代价。
        return new GPMatchedRecipe(recipe.recipe(), inputs, fluidInputs,
                outputs, fluidOutputs, baseTime * multiplier, recipe.energyPerTick());
    }

    /**
     * 机器实际能运行的最大倍数，以 {@code wanted} 为上限。
     *
     * <p>尝试任何值之前先把范围收窄两次。对端口做一次除法给出材料最多能覆盖多少份——
     * 这是上界，因为条目可能争抢同一个堆，且忽略了输出空间。
     * 之后用折半而不是逐个走：'这个批次是否装得下'对倍数单调，
     * 因为每一项需求与每一项产物都随其增长，所以候选装得下则其下方的一切也装得下。</p>
     *
     * <p>端口紧张时折半很关键——最常见的情况是批次为一，而倒数法要先试遍所有被拒的值才到它。</p>
     */
    private int maxFeasibleMultiplier(GPMatchedRecipe recipe, int wanted) {
        if (wanted <= 1) {
            return 1;
        }
        GPRecipeInput available = createRecipeInput();
        long coverable = GPRecipeMatcher.capacity(itemInputsOf(recipe),
                Math.max(1, this.runCopies), available.getItems(), available.getFluids());
        // 输入全部解析为"无上限"的配方会报告 Long.MAX_VALUE。乘出来会构造出足以耗尽堆的缩放列表，
        // 因此批次被限制在机器物理上本来就能运行的规模。
        coverable = Math.min(coverable, MAX_SEARCHED_MULTIPLIER);
        int high = (int) Math.min(wanted, coverable);
        if (high <= 1) {
            return 1;
        }
        if (fits(recipe, high)) {
            return high;
        }

        // 下面的搜索把 1 当作已知可行，因此这里要检查而不是假定：输出空间仍可能拒绝朴素批次，
        // 而对一个根本跑不了的批次回答 1 会启动一次永远完不成的合成。
        if (!fits(recipe, 1)) {
            return 1;
        }

        // 不变式：low 已知可行，high 已知不可行。收紧间隙后 low 即答案，
        // 每一次探测都是真实的适配检查——下降途中不会跳过任何候选。
        int low = 1;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (fits(recipe, middle)) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /**
     * 端口里是否有配方的物品输入。
     *
     * <p>经由 {@link GPRecipeMatcher} 而不是基类的匹配器：反应可以仅按 id 要求某个物品
     * （例如用过的冷却单元），这是精确组件比较无法表达的。</p>
     *
     * <p>数量用配方自身的，因此倍数是并行乘以批次候选——记录的物品列表已被缩放，
     * 在此使用会丢失逐条目的组件规则。</p>
     */
    private boolean matchesItems(GPMatchedRecipe matched, int batchCandidate,
                                 GPRecipeInput available) {
        long copies = (long) Math.max(1, this.runCopies) * Math.max(1, batchCandidate);
        return GPRecipeMatcher.plan(itemInputsOf(matched), copies, available.getItems()) != null;
    }

    /**
     * 本次运行取走的物品输入，已过概率过滤。
     *
     * <p>没有概率性条目时用配方自己的列表，因此常见路径不受影响；否则用从本次运行抽取结果中
     * 过滤出的列表。</p>
     */
    private List<GPRecipeStack> consumedItemInputs(GPMatchedRecipe matched) {
        if (!(matched.recipe() instanceof GPRecipe reaction) || this.rolledInputs == null) {
            return itemInputsOf(matched);
        }
        List<GPRecipeStack> items = new ArrayList<>();
        for (GPRecipeStack entry : consumedInputsOf(reaction)) {
            if (entry.kind() == GPRecipeStackKind.ITEM) {
                items.add(entry);
            }
        }
        return items;
    }

    /**
     * 已匹配配方的物品输入，并行的与批次的份数已折入。
     *
     * <p>从配方读取而不是从匹配记录读取，以保留逐条目的组件规则；
     * 记录里的物品列表在构建时已被压平为普通栈。</p>
     */
    private static List<GPRecipeStack> itemInputsOf(GPMatchedRecipe matched) {
        if (matched.recipe() instanceof GPRecipe reaction) {
            return reaction.inputs();
        }
        // 本机未定义的配方：退回压平的物品列表，它精确匹配——
        // 未知配方类型能携带的唯一规则。
        List<GPRecipeStack> inputs = new ArrayList<>();
        for (ItemStack stack : matched.itemInputs()) {
            if (!stack.isEmpty()) {
                inputs.add(new GPRecipeStack(GPRecipeStackKind.ITEM,
                        BuiltInRegistries.ITEM.getKey(stack.getItem()),
                        stack.getCount(), null));
            }
        }
        return inputs;
    }

    /**
     * 已匹配配方的流体输入，已缩放。
     */
    private static List<GPRecipeStack> fluidInputsOf(GPMatchedRecipe matched) {
        if (matched.recipe() instanceof GPRecipe reaction) {
            return reaction.inputs();
        }
        List<GPRecipeStack> inputs = new ArrayList<>();
        for (FluidStack stack : matched.fluidInputs()) {
            if (!stack.isEmpty()) {
                inputs.add(new GPRecipeStack(GPRecipeStackKind.FLUID,
                        BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                        stack.getAmount(), null));
            }
        }
        return inputs;
    }

    /**
     * 每个缩放后的输入是否可得，每个缩放后的输出是否装得下。
     */
    private boolean fits(GPMatchedRecipe recipe, int multiplier) {
        GPRecipeInput available = createRecipeInput();
        if (!matchesItems(recipe, multiplier, available)) {
            return false;
        }
        if (!GPRecipeMatcher.matchesFluids(
                fluidInputsOf(recipe),
                (long) Math.max(1, this.runCopies) * Math.max(1, multiplier),
                available.getFluids())) {
            return false;
        }

        List<ItemStack> outputs = mergeItems(scaleItems(recipe.itemOutputs(), multiplier));
        List<FluidStack> fluidOutputs = mergeFluids(scaleFluids(recipe.fluidOutputs(), multiplier));

        // 打开"销毁多余"时，输出空间不再限制批次：多余部分在交付时销毁，
        // 因此倍数只受输入限制。不过类型化输入仍须在手——它们是被消耗的，不是凭空产出的。
        if (this.voidOutput) {
            return fitsTypedInputs(recipe, multiplier);
        }

        // 物品与流体输出端口，按基类解析它们的方式解析：经由结构自身的端口绑定，
        // 因为它内部使用的辅助方法是私有的。两类都在此检查——装满的流体罐与装满的物品槽
        // 同样会卡住机器，而且背后不再有缓冲吸收多余部分。
        List<IItemHandler> itemHandlers = new ArrayList<>();
        List<IFluidHandler> fluidHandlers = new ArrayList<>();
        for (GPPortBinding port : sortedPorts()) {
            if (port.isInput()) {
                continue;
            }
            if (port.kind() == GPPortKind.ITEM || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.ITEM.capability(this.level, port.pos());
                }
                if (capability instanceof IItemHandler handler) {
                    itemHandlers.add(handler);
                }
            }
            if (port.kind() == GPPortKind.FLUID || port.kind() == GPPortKind.GENERAL) {
                Object capability = null;
                if (this.level != null) {
                    capability = GPPortKind.FLUID.capability(this.level, port.pos());
                }
                if (capability instanceof IFluidHandler handler) {
                    fluidHandlers.add(handler);
                }
            }
        }
        // 一起提供，使产物可以落在任何有空位的仓里。逐个仓询问会拒绝一次几个仓合起来显然装得下的合成。
        if (!GPRecipeMatcher.canInsertItems(outputs, itemHandlers)
                || !fitsFluids(fluidHandlers, fluidOutputs)) {
            return false;
        }
        // 另外两类同样限制批次：已装别的东西的仓放不下放大后的产物，
        // 而到合成开始后才发现就会丢掉它。因此批次模式也受它们限制，并受已折入配方的并行份数限制——
        // 所以要用 totalCopies，而不只是批次候选。
        return fitsTypedOutputs(recipe, multiplier) && fitsTypedInputs(recipe, multiplier);
    }

    /**
     * 一次适配检查必须为类型化空间预留的份数总和。
     *
     * <p>{@code batchCandidate} 只是正在考虑的批次；配方已被并行缩放过，
     * 因此真正的倍数应为该字段乘以这个候选。只用候选会让某配方通过检查，
     * 然后在完成时撑爆仓库。</p>
     */
    private int totalCopies(int batchCandidate) {
        long total = (long) Math.max(1, this.runCopies) * Math.max(1, batchCandidate);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /**
     * 缩放后的要素与化学品产物是否装得进输出端口。
     */
    private boolean fitsTypedOutputs(GPMatchedRecipe matched, int batchCandidate) {
        if (!(matched.recipe() instanceof GPRecipe reaction)) {
            return true;
        }
        if (this.level == null) {
            return false;
        }
        // 并行在此检查运行之前就缩放了配方，因此预留量是批次候选乘以已在运行的量。
        int multiplier = totalCopies(batchCandidate);
        for (GPRecipeStack product : reaction.outputs()) {
            if (product.kind() != GPRecipeStackKind.ESSENTIA
                    && product.kind() != GPRecipeStackKind.CHEMICAL) {
                continue;
            }
            long remaining = product.amount() * multiplier;
            for (AbstractGPPortBE stored : typedPorts(false)) {
                if (remaining <= 0) {
                    break;
                }
                if (product.kind() == GPRecipeStackKind.ESSENTIA
                        && stored.kind().holdsEssentia()) {
                    remaining -= GPPortStorages.essentiaRoom(
                            stored.essentiaStorage(), product.id(), remaining);
                } else if (product.kind() == GPRecipeStackKind.CHEMICAL
                        && stored.kind().holdsChemical()) {
                    remaining -= GPPortStorages.chemicalRoom(
                            stored.chemicalStorage(), product.id(), remaining);
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 缩放后的要素与化学品输入是否在手。
     */
    private boolean fitsTypedInputs(GPMatchedRecipe matched, int batchCandidate) {
        return matched.recipe() instanceof GPRecipe reaction
                && typedInputsAvailable(reaction, totalCopies(batchCandidate));
    }

    /**
     * {@code stacks} 中的每个流体是否都能装进 {@code handlers}，必要时溢出。
     *
     * <p>模拟而不实际执行：每个罐被询问愿意接受多少，接受量在下个罐尝试前扣除。
     * 顺序与交付一致，因此通过检查的合成都确实装得下。</p>
     */
    private static boolean fitsFluids(List<IFluidHandler> handlers, List<FluidStack> stacks) {
        List<FluidStack> remaining = new ArrayList<>();
        for (FluidStack stack : stacks) {
            if (!stack.isEmpty()) {
                remaining.add(stack.copy());
            }
        }
        for (IFluidHandler handler : handlers) {
            if (remaining.isEmpty()) {
                break;
            }
            List<FluidStack> next = new ArrayList<>();
            for (FluidStack stack : remaining) {
                // 对整个处理器调用一次，方式与交付填充它时相同：它本身已覆盖自己的各个罐，
                // 再循环各罐只会反复询问第一个。
                int accepted = handler.fill(stack,
                        IFluidHandler.FluidAction.SIMULATE);
                if (accepted < stack.getAmount()) {
                    next.add(stack.copyWithAmount(stack.getAmount() - accepted));
                }
            }
            remaining = next;
        }
        return remaining.isEmpty();
    }

    /**
     * 尽可能多地插入 {@code stacks}，并返回剩下的部分。
     *
     * <p>接受量先通过模拟测量，因为 {@code insertItem} 报告的是每个槽的剩余而不是整份列表的：
     * 它逐槽调用，每次传入栈的当前余量。这也是单格处理器拒绝已存于他处的同类的方式，
     * 因此模拟顺带遵守了该模式。</p>
     */
    private static List<ItemStack> insertAndLeftover(IItemHandler handler, List<ItemStack> stacks) {
        List<ItemStack> leftover = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            if (!remaining.isEmpty()) {
                leftover.add(remaining);
            }
        }
        return leftover;
    }

    /**
     * {@link #insertAndLeftover} 的流体版本。
     */
    private static List<FluidStack> fillAndLeftover(IFluidHandler handler, List<FluidStack> stacks) {
        List<FluidStack> leftover = new ArrayList<>();
        for (FluidStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            // 一次调用而不是每罐一次。处理器本身已覆盖自己的各个罐——循环填充只会反复向第一个罐要空间，
            // 于是大于单罐量的条目永远无法分散到旁边的空罐里。
            int accepted = handler.fill(stack,
                    IFluidHandler.FluidAction.EXECUTE);
            if (accepted < stack.getAmount()) {
                leftover.add(stack.copyWithAmount(stack.getAmount() - accepted));
            }
        }
        return leftover;
    }

    /**
     * 把同种物品的条目合并为一个并求和。
     *
     * <p>这与把栈合并到堆叠上限不是一回事：它把总量留在一个条目里，
     * 使机器其余部分思考的是"这种物品有多少"，而不是它恰好被写成多少行。</p>
     */
    private static List<ItemStack> mergeItems(List<ItemStack> stacks) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            boolean folded = false;
            for (ItemStack existing : merged) {
                if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    existing.setCount((int) Math.min(Integer.MAX_VALUE,
                            (long) existing.getCount() + stack.getCount()));
                    folded = true;
                    break;
                }
            }
            if (!folded) {
                merged.add(stack.copy());
            }
        }
        return merged;
    }

    /**
     * {@link #mergeItems} 的流体版本。
     */
    private static List<FluidStack> mergeFluids(List<FluidStack> stacks) {
        List<FluidStack> merged = new ArrayList<>();
        for (FluidStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            boolean folded = false;
            for (FluidStack existing : merged) {
                if (existing.is(stack.getFluid())) {
                    existing.setAmount((int) Math.min(Integer.MAX_VALUE,
                            (long) existing.getAmount() + stack.getAmount()));
                    folded = true;
                    break;
                }
            }
            if (!folded) {
                merged.add(stack.copy());
            }
        }
        return merged;
    }

    /**
     * 乘算物品数量，空条目保持不变。
     */
    private static List<ItemStack> scaleItems(List<ItemStack> stacks, int multiplier) {
        List<ItemStack> scaled = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack copy = stack.copy();
            // 饱和乘法：巨大批次不能让数量回绕成负数或极小值。
            copy.setCount((int) Math.min(Integer.MAX_VALUE, (long) stack.getCount() * multiplier));
            scaled.add(copy);
        }
        return scaled;
    }

    /**
     * 乘算流体数量，空条目保持不变。
     */
    private static List<FluidStack> scaleFluids(List<FluidStack> stacks, int multiplier) {
        List<FluidStack> scaled = new ArrayList<>(stacks.size());
        for (FluidStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            FluidStack copy = stack.copy();
            copy.setAmount((int) Math.min(Integer.MAX_VALUE, (long) stack.getAmount() * multiplier));
            scaled.add(copy);
        }
        return scaled;
    }

    /**
     * 把正在运行的配方转成界面绘制的普通列表。
     *
     * <p>在服务器端读取，使界面永远不需要知道任何配方类。本模组自己的反应携带可能包含流体与化学品的
     * 类型化产物；基类匹配的任何其他配方类型则由其物品与流体产物压平，
     * 这让即使本机未定义的配方列表也保持正确。</p>
     */
    private List<GPRecipeStack> productsOf(GPMatchedRecipe matched) {
        // 本模组自己的反应携带类型化产物，因此直接使用：缩放它只是一次乘法，
        // 而压平它会完全丢掉要素与化学品——它们没有可压平成的物品或流体形式。
        if (matched.recipe() instanceof GPRecipe reaction) {
            // 本次运行的抽取决定到底哪些输出存在，因此预览列出的正是将要交出的东西，
            // 而不是配方可能产出的一切。
            List<GPRecipeStack> authored = producedOutputsOf(reaction);
            int multiplier = copiesOf(matched);
            if (multiplier <= 1) {
                return authored;
            }
            List<GPRecipeStack> scaled = new ArrayList<>(authored.size());
            for (GPRecipeStack stack : authored) {
                scaled.add(new GPRecipeStack(stack.kind(), stack.id(),
                        stack.amount() * multiplier, stack.tag(), stack.chance()));
            }
            return scaled;
        }

        List<GPRecipeStack> flattened = new ArrayList<>();
        for (ItemStack stack : matched.itemOutputs()) {
            if (!stack.isEmpty()) {
                flattened.add(new GPRecipeStack(GPRecipeStackKind.ITEM,
                        BuiltInRegistries.ITEM.getKey(stack.getItem()),
                        stack.getCount(), null));
            }
        }
        for (FluidStack stack : matched.fluidOutputs()) {
            if (!stack.isEmpty()) {
                flattened.add(new GPRecipeStack(GPRecipeStackKind.FLUID,
                        BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                        stack.getAmount(), null));
            }
        }
        return flattened;
    }

    /**
     * 完成的合成交付的物品产物，已过其抽取。
     *
     * <p>由 {@link #productsOf} 推导而不是取自记录自己的列表，使概率过滤在此同样适用：
     * 记录仍携带每个编写的输出，直接交付会把玩家抽取时被拒的条目也给出去。</p>
     */
    private List<ItemStack> deliveredItemOutputs(GPMatchedRecipe finished) {
        List<ItemStack> items = new ArrayList<>();
        for (GPRecipeStack product : productsOf(finished)) {
            if (product.kind() != GPRecipeStackKind.ITEM) {
                continue;
            }
            ItemStack stack = product.toItemStack();
            if (!stack.isEmpty()) {
                items.add(stack);
            }
        }
        return items;
    }

    /**
     * 完成的合成交付的流体产物，已过其抽取。
     */
    private List<FluidStack> deliveredFluidOutputs(GPMatchedRecipe finished) {
        List<FluidStack> fluids = new ArrayList<>();
        for (GPRecipeStack product : productsOf(finished)) {
            if (product.kind() != GPRecipeStackKind.FLUID) {
                continue;
            }
            FluidStack stack = product.toFluidStack();
            if (!stack.isEmpty()) {
                fluids.add(stack);
            }
        }
        return fluids;
    }

    /**
     * 完成的合成的要素与化学品产物，按其批次规模缩放。
     *
     * <p>从配方读取而不是从基类的匹配视图读取，后者只携带物品与流体。
     * 批次倍数从物品总量还原，因为那个视图正是记录它的地方。</p>
     */
    private List<GPRecipeStack> typedOutputsOf(GPMatchedRecipe finished) {
        return productsOf(finished);
    }


    /**
     * 清空本次运行的掷点结果与期望值结算标志。
     *
     * <p>结束、跳闸或拆掉运行之后必须调用：残留的标志会让下一次开工的空间检查
     * 误以为抽取结果已经含份数，从而按一份来检查多份产物。</p>
     */
    private void clearRollState() {
        this.rolledInputs = null;
        this.rolledOutputs = null;
        this.rolledByExpectation = false;
    }

    /**
     * 一次已匹配运行代表多少份配方。
     *
     * <p>读自 {@link #runCopies}，并行与批次在缩放时各自乘过它。改从物品列表推导——之前的做法——
     * 只对带物品产出的配方有效，会让纯要素与化学品的配方不被缩放。
     * 因此类型化用量与物品、流体遵循完全相同的倍数。</p>
     *
     * <p>运行未被缩放时回退到 1，调用方查看的是本次合成开始之前匹配的记录时则回退到旧的推导方式：
     * 猜高了会多交付。</p>
     */
    private int copiesOf(GPMatchedRecipe matched) {
        // 已按期望值结算的抽取把份数折进了用量。回答 1 可避免依赖它的四处——
        // 预览、消耗、空间检查与交付——去乘一个已不再是"每份"的数字。
        if (this.rolledByExpectation) {
            return 1;
        }
        if (this.runCopies > 1) {
            return this.runCopies;
        }
        if (!(matched.recipe() instanceof GPRecipe reaction)) {
            return 1;
        }
        long authored = 0L;
        for (GPRecipeStack stack : reaction.outputs()) {
            if (stack.kind() == GPRecipeStackKind.ITEM) {
                authored += stack.amount();
            }
        }
        long delivered = 0L;
        for (ItemStack stack : matched.itemOutputs()) {
            delivered += stack.getCount();
        }
        if (authored <= 0 || delivered <= authored) {
            return 1;
        }
        long ratio = delivered / authored;
        // 合并后的列表可能因取整少掉几个，因此只有整除时才信任这个比值；
        // 否则按单次合成处理，而不是多交付。
        return ratio * authored == delivered ? (int) Math.min(ratio, Integer.MAX_VALUE) : 1;
    }

    /**
     * 把产物列表镜像给所有靠得足够近、可能开着界面的玩家。
     *
     * <p>只在状态切换时发送——开始与结束——因为整次合成期间列表是常量；
     * 界面显示的进度来自菜单自己的数据槽。中途打开界面的玩家由 {@link #sendProductsTo} 补上。</p>
     */
    private void broadcastProducts() {
        if (!(this.level instanceof ServerLevel server)) {
            return;
        }
        broadcastProductsNearby(server, this.activeProducts, this.activeProcessingTime);
    }

    /**
     * 产物广播的作用半径（方块）。
     *
     * <p>足够覆盖一台大型机器的全部工作面：玩家站在结构的任何一角都应当收到更新。</p>
     */
    protected static final double PRODUCT_BROADCAST_RADIUS = 64.0D;

    /**
     * 把产物列表广播给附近客户端的钩子。
     *
     * <p>api 只决定"什么时候广播"——合成开始与结束；用什么传输、发什么包属于实现层，
     * 因此这里默认为什么都不做，由实现方接上自己的网络通道。</p>
     *
     * @param level         机器所在的服务端世界
     * @param products      本次运行的产物，空列表表示没有在跑
     * @param processingTime 一次合成的时长（tick），用于把每份用量换算成速率
     */
    protected void broadcastProductsNearby(
            ServerLevel level, List<GPRecipeStack> products, int processingTime) {
    }

    /**
     * 把当前产物列表发给一名玩家。
     *
     * <p>在界面打开时调用：上面的广播只在状态切换时触发，因此中途打开机器的玩家
     * 否则会看到空列表，直到合成结束。</p>
     */
    public void sendProductsTo(ServerPlayer player) {
        // 锁定 id 与产物一同发送，使打开界面的玩家立即看到固定的配方，
        // 而不必等下一次锁定变化。
        sendMachineStateToPlayer(player, this.activeProducts, this.activeProcessingTime,
                this.lockedRecipeId);
    }

    /**
     * 把界面所需的机器状态发给一名玩家的钩子。
     *
     * <p>与广播分开成一个钩子：这里描述的是"某个人刚打开窗口"的情形，
     * 实现方可以顺手把别的一次性状态一并带上，而不必再走一次广播。</p>
     *
     * @param player         接收快照的玩家
     * @param products       本次运行的产物，空列表表示没有在跑
     * @param processingTime 一次合成的时长（tick）
     * @param lockedRecipe   锁定的配方 id，没有锁定时为 {@code null}
     */
    protected void sendMachineStateToPlayer(
            ServerPlayer player, List<GPRecipeStack> products, int processingTime,
            @Nullable ResourceLocation lockedRecipe) {
    }

    /**
     * 把固定的配方 id（或其缺失）镜像给附近客户端。
     *
     * <p>只在状态切换时发送：锁定生效期间 id 不会变化，因此没有每 tick 重复的必要。</p>
     */
    private void broadcastRecipeLock() {
        if (!(this.level instanceof ServerLevel server)) {
            return;
        }
        broadcastRecipeLockNearby(server, this.lockedRecipeId);
    }

    /**
     * 把锁定配方广播给附近客户端的钩子。
     *
     * <p>与 {@link #broadcastProductsNearby} 同样只由实现方决定传输方式。</p>
     *
     * @param level        机器所在的服务端世界
     * @param lockedRecipe 锁定的配方 id，没有锁定时为 {@code null}
     */
    protected void broadcastRecipeLockNearby(
            ServerLevel level, @Nullable ResourceLocation lockedRecipe) {
    }

    /**
     * 从能源输入端口抽取 {@code amount} FE，全有或全无。
     *
     * <p>先检查存储总量，使缺口不会留下部分支付：端口在同一 tick 内无法补充，
     * 半付的 tick 会变成丢失的能量。</p>
     */
    private boolean consumeEnergy(BigInteger amount) {
        if (amount.signum() <= 0) {
            return true;
        }
        // 存储与 FE API 都只说 int，因此超过该范围的账单无法支付：
        // 拒绝它就像其他任何缺口一样跳闸，这才是诚实的回答。
        if (amount.compareTo(BIG_INT_MAX) > 0) {
            return false;
        }
        int needed = amount.intValue();
        if (this.getStoredInputEnergy() < needed) {
            return false;
        }
        int remaining = needed;
        for (var handler : getEnergyInputHandlers()) {
            if (remaining <= 0) {
                break;
            }
            remaining -= handler.extractEnergy(remaining, false);
        }
        return remaining <= 0;
    }

    public boolean isRunning() {
        return this.running;
    }

    /**
     * 机器每 tick 可接受的能量的总量。
     *
     * <p>由基类计算其自身合计时所用的同一批处理器求和，使提示与机器绝不会互相矛盾。
     * 本模组自己的缓冲为零容量，因此这恰好是能源输入端口的和。</p>
     */
    public int getInputEnergyRate() {
        long total = 0L;
        for (var handler : getEnergyInputHandlers()) {
            total += handler.getMaxEnergyStored() > 0 ? handler.receiveEnergy(Integer.MAX_VALUE, true) : 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public int getStateFlags() {
        int flags = 0;
        if (this.lockRecipe) {
            flags |= AbstractGPHostMenu.FLAG_LOCK_RECIPE;
        }
        if (this.voidOutput) {
            flags |= AbstractGPHostMenu.FLAG_VOID_OUTPUT;
        }
        if (this.batchMode) {
            flags |= AbstractGPHostMenu.FLAG_BATCH_MODE;
        }
        if (this.isolateInput) {
            flags |= AbstractGPHostMenu.FLAG_ISOLATE_INPUT;
        }
        if (this.running) {
            flags |= AbstractGPHostMenu.FLAG_RUNNING;
        }
        return flags;
    }

    /**
     * 打开或关闭配方锁定。
     *
     * <p>打开时若已有反应在进行，则立即固定，因此中途按下按钮会保留那条配方；
     * 否则锁定保持开放，启动的下一条配方被采纳。关闭时忘记固定的 id，
     * 因为关闭的锁定绝不能悄悄继续限制搜索。</p>
     */
    private void toggleRecipeLock() {
        this.lockRecipe = !this.lockRecipe;
        if (this.lockRecipe) {
            // 有配方在运作时锁定它；空闲时清空目标，由下一条启动的配方接替。
            this.lockedRecipeId = this.activeRecipe == null
                    ? null
                    : recipeIdOf(this.activeRecipe);
        } else {
            this.lockedRecipeId = null;
        }
        broadcastRecipeLock();
    }

    /**
     * 固定配方的 id，什么都没固定时为 {@code null}。
     */
    @SuppressWarnings("unused")
    @Nullable
    public ResourceLocation getLockedRecipeId() {
        return this.lockedRecipeId;
    }

    /**
     * 处理界面按钮之一。在服务器端由
     * {@link AbstractGPHostMenu#clickMenuButton} 调用。
     */
    public boolean handleMenuButton(Player player, int button) {
        switch (button) {
            case AbstractGPHostMenu.BUTTON_TOGGLE_LOCK -> toggleRecipeLock();
            case AbstractGPHostMenu.BUTTON_TOGGLE_VOID -> this.voidOutput = !this.voidOutput;
            case AbstractGPHostMenu.BUTTON_TOGGLE_BATCH -> this.batchMode = !this.batchMode;
            case AbstractGPHostMenu.BUTTON_TOGGLE_ISOLATE -> {
                this.isolateInput = !this.isolateInput;
                // 分组刚刚改变，上次搜索定下的组已陈旧。丢弃它可强制下一 tick 重新搜索，
                // 而不是让机器继续从新设置不会包含的端口取用。
                this.selectedChannel = null;
                this.lastInputSignature = Integer.MIN_VALUE;
                this.lastRecipeSearchVersion = -1;
            }
            case AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING -> {
                if (!toggleRunning()) {
                    return false;
                }
            }
            case AbstractGPHostMenu.BUTTON_REFRESH -> refreshStructure();
            case AbstractGPHostMenu.BUTTON_DISMANTLE -> {
                // 拆除会移除本方块，因此之后没有东西可标脏或同步；
                // 方块移除本身就是通知客户端的东西。
                return dismantleStructure(player);
            }
            default -> {
                return false;
            }
        }
        setChanged();
        syncToClient();
        return true;
    }

    /**
     * 开/关切换。
     *
     * <p>只有结构确实存在时才允许开机：开关先做一次检查，失败时回落到关，
     * 因此开关永远不会与机器周围的形状矛盾。</p>
     *
     * <p>关机对玩家可见的一切立即生效——按钮变成暂停、贴图重绘——但已在进行的反应会继续跑到结束。
     * 这是有意的：中途中止会毁掉机器已消耗的输入，那比跑完这一批糟糕得多。完成后不再启动新工作。</p>
     */
    @SuppressWarnings("SameReturnValue")
    private boolean toggleRunning() {
        if (this.running) {
            this.running = false;
            this.stopReason = GPHostStatus.OFF;
            applyRunningState();
            return true;
        }

        // 开机时重新校验形状：玩家可能在上次十秒扫描之后完成了它，也可能破坏了它，
        // 而开关必须反映实际情况。
        refreshStructure();
        if (!isFormed()) {
            this.running = false;
            this.stopReason = GPHostStatus.BROKEN_STRUCTURE;
            applyRunningState();
            return true;
        }
        this.running = true;
        // 清除上一次的失败，使状态行描述本次尝试。
        this.stopReason = GPHostStatus.OFF;
        applyRunningState();
        return true;
    }

    /**
     * 手动刷新/开关机之后立刻允许找配方，并把面板与开关状态同步到新形状。
     */
    protected void onStructureRefreshed() {
        this.recipeSearchCooldown = 0;
        if (this.structure != null) {
            applyCasingToPorts();
        }
        applyRunningState();
    }

    /**
     * 周期扫描确认形状仍有效：端口可能被换成另一类，面板需要跟随。
     */
    protected void onStructureMaintained() {
        this.recipeSearchCooldown = 0;
        applyCasingToPorts();
    }


    /**
     * 形状不再匹配时把端口恢复为标准面板。
     *
     * <p>从失效路径调用而不是只在拆除时调用：机器可能因墙被破坏而散架，
     * 而那些端口仍在世界中，不能继续保留一个属于已消失形状的面板。</p>
     */
    private void clearCasingFromPorts() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        for (BlockPos pos : this.restyledPorts) {
            BlockState portState = this.level.getBlockState(pos);
            if (!(portState.getBlock() instanceof AbstractGPPortBlock port)
                    || !portState.hasProperty(AbstractGPPortBlock.CASING)) {
                continue;
            }
            // 恢复为端口自身等级的外壳，而不是通用面板：未成型的仓应读作它所属的电压，
            // 与刚放置时相同。
            int resting = tierShellIndex(port.portTier().colours());
            if (portState.getValue(AbstractGPPortBlock.CASING) != resting) {
                this.level.setBlock(pos, portState.setValue(AbstractGPPortBlock.CASING, resting),
                        Block.UPDATE_ALL);
            }
        }
        this.restyledPorts.clear();
    }

    /**
     * 转动机器会丢弃旧形状并关闭运行；重新匹配由基类完成。
     */
    protected void onStructureReoriented() {
        this.running = false;
        this.recipeSearchCooldown = 0;
        applyRunningState();
    }

    /**
     * 拆除整个形状（含主机），并把每个方块交给玩家。
     *
     * <p>方块直接转为物品而不走 {@code destroyBlock}，后者会在地上生成散落的掉落物：
     * 玩家要求部件进入自己的背包，因此每件部件都交给 {@link #collectForPlayer}
     * ——默认实现只是把它掉在机器处，实现方则可以让它直接进背包，装不下的留在原地。</p>
     *
     * <p>当 {@code avaritia_more_items} 在场时——本类也只在那时存在——收集到的栈会先打包成更好的物质球。</p>
     */
    private boolean dismantleStructure(Player player) {
        if (this.level == null || this.level.isClientSide) {
            return false;
        }

        GPStructure structure = getStructure();
        if (structure == null) {
            // 未装配：主机周围没有属于本机的东西，因此只拆下主机本身。
            // 在此移除整个形状会删掉玩家的墙，这正是拆除按钮绝不能做的事。
            return dismantleHostOnly(player);
        }

        // 在失效之前先记录布局：基类会在那一步清空它的结构字段。
        List<BlockPos> shape = new ArrayList<>(structure.getBlocksExcludingMaster());

        List<ItemStack> parts = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        // 在移除方块之前：处理器存在于那些方块实体上。
        collectPortContents(parts, fluids);
        for (BlockPos pos : shape) {
            collectBlock(parts, pos);
        }

        // 主机本身也属于这趟搬运，因此与其余部分一并打包，
        // 而不是作为单独一个栈到达。
        parts.add(createHostStack());

        // 把存放的控制器物品一并带走，否则破坏主机会让它单独掉在地上，
        // 与其余部件分离。
        ItemStack stored = this.controllerSlot.getStackInSlot(0);
        if (!stored.isEmpty()) {
            parts.add(stored.copy());
            this.controllerSlot.setStackInSlot(0, ItemStack.EMPTY);
        }

        // 直接清空装配而不调用 invalidateStructure：那条路径还会向附近玩家广播"失效"消息，
        // 而此处机器是被有意拆解的，那会造成误解。方块随后也会消失。
        // 先解冻端口，此时位置仍然可知：方块即将被移除，
        // 留在它们上面的锁定会让归还的物品无法使用。
        setChannelsLocked(false);
        clearCasingFromPorts();
        this.activeChannel = null;
        this.activeMode = null;
        this.selectedChannel = null;
        this.structure = null;
        this.running = false;
        if (isGenerator()) {
            clearGeneratorWork();
        }

        // 在方块消失之前交出一切，此时本方块仍然完好。
        giveToPlayer(player, parts, fluids);

        // 移除形状，主机最后：主机就是本方块实体，它会停止存在。
        for (BlockPos pos : shape) {
            removeDismantledBlock(pos);
        }
        this.level.removeBlock(this.worldPosition, false);
        return true;
    }

    /**
     * 拆除时移除一格形状，不触发邻居更新。
     *
     * <p>{@code removeBlock} 会带 {@code UPDATE_NEIGHBORS}，拆掉承重机壳时挂在上面的灯笼会先
     * 自己弹落一次，等循环走到灯笼格时又已经被收进背包，于是地上多出一份灯笼。拆除路径已经
     * 逐格收集并清空内容，这里只需要安静地把方块换成空气。</p>
     */
    private void removeDismantledBlock(BlockPos pos) {
        if (this.level == null) {
            return;
        }
        // 只更新客户端并声明形状已知：带邻居形状更新时，拆掉承重机壳会让挂着的灯笼先弹落，
        // 于是同一盏灯笼既被收集一次、又在地上留一份。
        this.level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /**
     * 拆下半建的机器：主机加上图案区域内属于它的每个方块。
     *
     * <p>玩家改变主意时半放置的机器是常见情况，因此拆除按钮在那里也必须可用。
     * 方块通过遍历主机周围的图案几何并检测每个单元的判定条件来寻找，与成型使用同一套测试。
     * 只有判定条件接受该方块的单元才会被移除，因此仅仅位于包围盒内的墙——
     * 或玩家在图案要求别的东西处用作填充的自家机壳——保持不动。</p>
     */
    private boolean dismantleHostOnly(Player player) {
        // 与完整路径相同的细致扫描，使半建机器的仓交出其内容，
        // 而不是带着内容一起被移除。
        List<BlockPos> area = partialShapeBlocks();
        List<ItemStack> parts = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        collectPortContents(area, parts, fluids);

        for (BlockPos pos : area) {
            collectBlock(parts, pos);
        }

        parts.add(createHostStack());

        ItemStack stored = this.controllerSlot.getStackInSlot(0);
        if (!stored.isEmpty()) {
            parts.add(stored.copy());
            this.controllerSlot.setStackInSlot(0, ItemStack.EMPTY);
        }

        this.running = false;
        if (isGenerator()) {
            clearGeneratorWork();
        }
        giveToPlayer(player, parts, fluids);

        // 方块最后移除，使上面的部件收集期间本方块仍然有效。
        for (BlockPos pos : area) {
            removeDismantledBlock(pos);
        }
        if (this.level != null) {
            this.level.removeBlock(this.worldPosition, false);
        }
        return true;
    }

    /**
     * 图案区域内当前放有属于本机方块的位置。
     *
     * <p>遍历本模组自己的结构布局，也就是建造器填充、投影器绘制的那一份，
     * 因此半放置的机器恰按玩家被要求放置的单元来识别。通配单元被跳过：
     * 它们明确表示"任意皆可"，因此立在那里的东西属于玩家，必须保留。</p>
     *
     * <p>主机被跳过，因为调用方单独移除它；空气被跳过，因为没有东西可取。</p>
     */
    private List<BlockPos> partialShapeBlocks() {
        List<BlockPos> blocks = new ArrayList<>();
        if (this.level == null) {
            return blocks;
        }

        GPStructurePattern layout = GPStructurePatterns.layout(getPatternId());
        if (layout == null) {
            return blocks;
        }

        BlockState state = getBlockState();
        Direction facing = state.getValue(AbstractGPHostBlock.FACING);
        int roll = state.getValue(AbstractGPHostBlock.ROLL);
        boolean mirrored = state.getValue(AbstractGPHostBlock.MIRRORED);

        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.up(facing, roll);

        // 与 GPMultiblockBuilder 相同的锚点与单元映射，因此这些单元正是玩家被要求填充的那些。
        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                this.worldPosition, forwards, up, mirrored,
                master.column(),
                layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    if (layout.isWildcard(symbol)) {
                        continue;
                    }
                    String key = layout.keyAt(symbol);
                    if (key == null) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(
                            anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (pos.equals(this.worldPosition)) {
                        continue;
                    }
                    BlockState here = this.level.getBlockState(pos);
                    // 只有真正满足该单元键的方块才属于可取走之物。玩家用作填充的备用泥土，
                    // 或立在包围盒内的墙，都不匹配，留在原处。
                    if (here.isAir() || !matchesKey(key, here)) {
                        continue;
                    }
                    blocks.add(pos);
                }
            }
        }
        return blocks;
    }

    /**
     * {@code state} 是否满足某个结构键：方块 id 或 {@code #tag}。
     *
     * <p>与匹配器解析键的方式保持完全一致，因此这里计入的单元也是基类会接受的单元——
     * 否则拆除可能取走一个成型从未要求过的方块。</p>
     */
    private static boolean matchesKey(String key, BlockState state) {
        if (key.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(key.substring(1));
            return tagId != null
                    && state.is(TagKey.create(Registries.BLOCK, tagId));
        }
        ResourceLocation blockId = ResourceLocation.tryParse(key);
        return blockId != null
                && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(blockId);
    }

    /**
     * 主机自己的物品，携带界面标题曾显示的铁砧名。
     *
     * <p>不放进物质球：物质球无法携带自定义名称，而这个名称应当在拆解机器后存活下来。</p>
     *
     * <p>物品取自本方块所在的方块，而不是某个具名常量：两个反应釜共用同一个方块类，
     * 却是两个不同的方块，而拆除高级机器过去会归还基础控制器。</p>
     */
    private ItemStack createHostStack() {
        ItemStack host = new ItemStack(getBlockState().getBlock().asItem());
        if (this.customName != null) {
            host.set(DataComponents.CUSTOM_NAME, this.customName);
        }
        return host;
    }

    private void collectBlock(List<ItemStack> parts, BlockPos pos) {
        if (this.level == null) {
            return;
        }
        BlockState state = this.level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        // 不掷掉落、不计时运：每个方块恰好产出一个物品。用不依赖命中结果的重载。
        ItemStack stack = new ItemStack(state.getBlock());
        if (!stack.isEmpty()) {
            // 重命名过的端口必须以重命名状态回来。手挖时名称由方块自身的掉落保留，
            // 但拆除路径从方块状态自行构建物品，而方块状态不携带组件——
            // 因此名称在此拷贝过去。
            if (this.level.getBlockEntity(pos) instanceof AbstractGPPortBE port
                    && port.getCustomName() != null) {
                stack.set(DataComponents.CUSTOM_NAME,
                        port.getCustomName());
            }
            parts.add(stack);
        }
    }

    /**
     * 把所有端口倒空成两个集合：一个装物品，一个装流体。
     *
     * <p>整台机器的内容先汇集起来再一次打包，因此一次拆除产出一个物品球和一个流体球，
     * 而不是每个仓一个——这正是玩家理解的"更好的物质球"：
     * 机器回来后是几个球，而不是一面单独的栈墙。</p>
     *
     * <p>有意不携带能量：用过的仓只作为仓本身回来。电荷没有可承载的容器物品，
     * 而发明一个会让玩家能把电力当作背包物品搬来搬去。</p>
     */
    private void collectPortContents(List<ItemStack> items, List<FluidStack> fluids) {
        if (this.level == null) {
            return;
        }
        List<BlockPos> positions = new ArrayList<>();
        if (this.structure != null) {
            for (GPPortBinding port : this.structure.getPorts()) {
                positions.add(port.pos());
            }
        }
        collectPortContents(positions, items, fluids);
    }

    /**
     * 汇集 {@code positions} 处端口的内容。
     *
     * <p>由位置驱动而不是由已装配的结构驱动，因为半建的机器还没有结构对象——
     * 只有响应图案的方块。两条拆除路径各自找到自己的位置并交给这里，因此谁都不会忘记内容。</p>
     */
    private void collectPortContents(
            List<BlockPos> positions, List<ItemStack> items, List<FluidStack> fluids) {
        if (this.level == null) {
            return;
        }
        for (BlockPos pos : positions) {
            if (!(this.level.getBlockEntity(pos) instanceof AbstractGPPortBE entity)) {
                continue;
            }
            if (entity.itemHandler() != null) {
                IItemHandler handler = entity.itemHandler();
                if (handler != null) {
                    for (int slot = 0; slot < handler.getSlots(); slot++) {
                        ItemStack stack = handler.getStackInSlot(slot);
                        if (!stack.isEmpty()) {
                            items.add(stack.copy());
                            handler.extractItem(slot, stack.getCount(), false);
                        }
                    }
                }
            }
            if (entity.fluidHandler() != null) {
                IFluidHandler handler = entity.fluidHandler();
                if (handler != null) {
                    for (int tank = 0; tank < handler.getTanks(); tank++) {
                        FluidStack held = handler.getFluidInTank(tank);
                        if (held.isEmpty()) {
                            continue;
                        }
                        FluidStack drained = handler.drain(held,
                                IFluidHandler.FluidAction.EXECUTE);
                        if (!drained.isEmpty()) {
                            fluids.add(drained);
                        }
                    }
                }
            }
        }
    }

    /**
     * 把收集到的部件发送给玩家，打包成更好的物质球。
     *
     * <p>每个部件都进入同一个球，主机也不例外。所谓"更好的物质球"指的就是这个球，
     * 让球物品自己负责打包，机器就不必重新实现它的容量处理。</p>
     */
    @SuppressWarnings("unused")
    private void giveToPlayer(@Nullable Player player, List<ItemStack> parts) {
        giveToPlayer(player, parts, List.of());
    }

    /**
     * 发送收集到的部件以及端口内原有的内容，打包成物质球。
     *
     * <p>两类问题两个球：物品进更好的物质球，流体进流体球。
     * 各一个正是拆除的意义——十几个仓的内容回来是两个球，而不是散落一地的栈。</p>
     */
    private void giveToPlayer(
            @Nullable Player player, List<ItemStack> parts, List<FluidStack> fluids) {
        if (this.level == null) {
            return;
        }

        List<ItemStack> stacks = new ArrayList<>(parts);
        for (FluidStack fluid : fluids) {
            if (!fluid.isEmpty()) {
                ItemStack bucket = FluidUtil.getFilledBucket(fluid);
                if (!bucket.isEmpty()) {
                    stacks.add(bucket);
                }
            }
        }
        if (stacks.isEmpty()) {
            return;
        }

        Vec3 origin = Vec3.atCenterOf(this.worldPosition);
        List<ItemStack> merged = GPItemPickupUtil.mergeForPickup(stacks);
        if (player != null) {
            for (ItemStack stack : merged) {
                collectForPlayer(player, stack, origin);
            }
            return;
        }

        // 没有玩家可给：留在机器处的世界里，而不是销毁。
        for (ItemStack stack : merged) {
            Block.popResource(this.level, this.worldPosition, stack);
        }
    }

    /**
     * 把一件部件交给玩家的钩子。
     *
     * <p>默认实现只把栈作为掉落物生成在机器中心，由原版拾取逻辑处理；玩家仍会拿到东西，
     * 只是一件一件地掉在地上。实现方可以覆盖它去走自己的入库流程
     * （例如本模组的"直接进背包、装不下的留在原地"）。</p>
     *
     * @param player 接收部件的玩家
     * @param stack  要交出的部件
     * @param origin 机器中心，掉落物从这里生成
     */
    protected void collectForPlayer(Player player, ItemStack stack, Vec3 origin) {
        if (this.level == null) {
            return;
        }
        Block.popResource(this.level, BlockPos.containing(origin), stack);
    }

    /**
     * 本机搜索的配方类型，按优先级排列。
     *
     * <p>用列表而不是单一类型，因为一台机器可以接受多套：高级反应釜既运行自己的配方
     * <em>也</em>运行基础反应釜的配方，这样升级建造不会让玩家已有的每个图案作废。</p>
     */
    protected abstract List<RecipeType<GPRecipe>> recipeTypes();

    /**
     * 是否为产能机器（燃煤发电机这类）。
     *
     * <p>产能机器不消耗能源仓的电，改为把燃料热值注入动力仓；因此它接受动力仓替
     * 代机壳、结构校验要求恰好一个动力仓，并且在结构失效时保留热值缓存与在跑配方。</p>
     */
    protected boolean isGenerator() {
        return false;
    }

    /** 产能机器每 tick 向动力仓输出的 FE；由实现按动力仓等级决定。 */
    protected int generatorPowerPerTick(GPPortTier tier) {
        return 0;
    }

    /** 当前热值缓存，供界面与 Jade 读取；耗能机器恒为 0。 */
    public long fuelBuffer() {
        return this.fuelBuffer;
    }

    /** 当前燃料周期的初始总热值，供 Jade 绘制缓存条；没有在跑配方时为 0。 */
    public long fuelBufferTotal() {
        if (this.activeRecipe != null
                && this.activeRecipe.recipe() instanceof GPCoalGeneratorRecipe) {
            return this.fuelBufferTotalValue;
        }
        return 0L;
    }

    public boolean isGeneratorPaused() {
        return isGenerator() && this.fuelPaused;
    }

    protected void serverTick(Level level) {
        // 在基础 tick 之前恢复存档合成，否则基类会先把材料交给新的合成。
        resumePendingRecipe(level);
        tickStructureAndRecipe(level);

        // 保持方块状态为权威：邻近外壳更新可能把一个孤立方块标成完整结构。
        applyRunningState();
    }

    /**
     * 图案匹配后的额外校验：机壳数量、空单元与电机仓。
     */
    protected @Nullable GPHostStructureProblem validateStructure(GPStructure structure) {
        return checkShapeMaterials(structure);
    }

    /**
     * 新装配：写入端口面板，按载入状态决定是否自动开机，并同步界面。
     */
    protected void onStructureFormed() {
        applyCasingToPorts();
        // 从磁盘读回的机器保留开关的原有状态，包括"关"。
        if (this.restoredFromDisk) {
            this.restoredFromDisk = false;
        } else {
            this.running = true;
        }
        this.stopReason = GPHostStatus.OFF;
        this.recipeSearchCooldown = 0;
        applyRunningState();
    }

    /**
     * 本机改动过层板的端口。
     *
     * <p>记录下来是因为恢复在结构消失之后运行：那时再遍历图案需要一个已不再匹配的形状。
     * 只列出本机真正改动过的端口，因此玩家建在另一台机器中的端口绝不会被打扰。</p>
     */
    private final Set<BlockPos> restyledPorts = new HashSet<>();

    /**
     * 把本机的机壳盖到当前形状的每个端口上。
     *
     * <p>机壳写进每个端口的方块实体，渲染器正是从那里读取：方块状态的值集是封闭的，
     * 无法命名一个来自开放集的机壳，而模型通过模型数据向实体询问。</p>
     *
     * <p>单元从本模组自己的布局遍历，而不是基类的端口列表，因为那个列表只含基类
     * 认定为端口的方块——漏斗或罐在本文规则下是端口，否则会被跳过。</p>
     */
    private void applyCasingToPorts() {
        if (this.level == null || this.level.isClientSide || this.structure == null) {
            return;
        }
        int casingIndex = portCasingIndex(casingBlock());

        // 从本模组自己的布局遍历，而不是基类的端口列表：那个列表只含基类匹配为端口的方块，
        // 而漏斗或罐按本模组规则是端口，按基类的则不是。
        for (BlockPos pos : shapeCells()) {
            BlockState portState = this.level.getBlockState(pos);
            if (!(portState.getBlock() instanceof AbstractGPPortBlock)
                    || !portState.hasProperty(AbstractGPPortBlock.CASING)) {
                continue;
            }
            if (portState.getValue(AbstractGPPortBlock.CASING) == casingIndex) {
                continue;
            }
            // 由状态携带：选择某面贴图的连接纹理钩子只会拿到状态，别无其他。
            this.level.setBlock(pos, portState.setValue(AbstractGPPortBlock.CASING, casingIndex),
                    Block.UPDATE_ALL);
            this.restyledPorts.add(pos.immutable());
        }

    }

    /**
     * 机壳方块对应的端口面板索引，即 {@code CASING} 属性的值。
     *
     * <p>方块到索引的对照表在实现层的注册表里，api 没有它，因此默认回答 {@code 0}
     * ——"不认识这个机壳"时用的通用面板。需要让端口显示本机机壳的实现方覆盖这里。</p>
     */
    protected int portCasingIndex(Block casing) {
        return 0;
    }

    /**
     * 某个颜色等级的端口外壳索引。
     *
     * <p>用于形状失效后把端口还原成它自身等级的外壳。等级表同样属于实现层，
     * 因此默认回答 {@code 0}（通用面板）；实现方覆盖它去查自己的等级外壳表。</p>
     */
    protected int tierShellIndex(GPColorTier tier) {
        return 0;
    }

    /**
     * 当前形状占据的每个位置。
     *
     * <p>由布局与主机自身朝向读取，与结构检查和投影器使用的是同一套映射。</p>
     */
    private List<BlockPos> shapeCells() {
        GPStructurePattern layout = GPStructurePatterns.layout(getPatternId());
        if (layout == null) {
            return List.of();
        }

        BlockState state = getBlockState();
        Direction facing = state.getValue(AbstractGPHostBlock.FACING);
        int roll = state.getValue(AbstractGPHostBlock.ROLL);
        boolean mirrored = state.getValue(AbstractGPHostBlock.MIRRORED);

        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.up(facing, roll);

        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                this.worldPosition, forwards, up, mirrored,
                master.column(),
                layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        List<BlockPos> cells = new ArrayList<>();
        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    cells.add(GPStructureOrientation.cell(
                            anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row));
                }
            }
        }
        return cells;
    }

    /**
     * 已装配的形状为何仍不可建造，可建造时为 {@code null}。
     *
     * <p>由源布局驱动而不是由匹配后的结构驱动，因为两类单元性质不同，
     * 而基类的图案在匹配之后已记不清哪是哪个：</p>
     *
     * <ul>
     *   <li>机壳单元需要真实机壳，而机壳标签也列出端口，因此全是总线的框架否则也能成型；</li>
     *   <li>"any" 单元是结构空隙，用于填充物或端口，对机壳数没有贡献——
     *       放在那里的机壳不算必需的那八个之一；</li>
     *   <li>发电机仓不属于任一类。它不是本机的一部分，因此可以立在空中，但绝不能立在机壳单元上。</li>
     * </ul>
     */
    @SuppressWarnings("unused")
    @Nullable
    private GPHostStructureProblem checkShapeMaterials(GPStructure structure) {
        GPStructurePattern layout = GPStructurePatterns.layout(getPatternId());
        if (this.level == null || layout == null) {
            return null;
        }

        BlockState state = getBlockState();
        Direction facing = state.getValue(AbstractGPHostBlock.FACING);
        int roll = state.getValue(AbstractGPHostBlock.ROLL);
        boolean mirrored = state.getValue(AbstractGPHostBlock.MIRRORED);
        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.up(facing, roll);

        // 与投影器相同的锚点与单元映射，因此这里判定的单元正是玩家被要求填充的那些。
        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                this.worldPosition, forwards, up, mirrored,
                master.column(),
                layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        int casings = 0;
        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    // "any" 单元是空隙。立在那里的任何东西都是填充物，不计入。
                    if (layout.isWildcard(symbol)) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(
                            anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (pos.equals(this.worldPosition)) {
                        continue;
                    }

                    BlockState here = this.level.getBlockState(pos);
                    if (isDynamoBlock(here)) {
                        // 只在机壳单元中可达："any" 单元已被跳过，
                        // 因此这里的发电机确实是在顶替机壳。
                        if (!isGenerator()) {
                            return GPHostStructureProblem.expectedBlock(pos,
                                    expectedBlockFor(layout, symbol),
                                    Component.translatable(
                                            "message.goldenparadigm.chemical_reactor.no_dynamo"));
                        }
                    } else if (here.is(casingBlock())) {
                        casings++;
                    }
                }
            }
        }
        if (casings < MIN_CASINGS) {
            return GPHostStructureProblem.casingCount(casings, MIN_CASINGS, casingBlock(),
                    Component.translatable(
                            "message.goldenparadigm.chemical_reactor.not_enough_casing",
                            MIN_CASINGS));
        }
        return null;
    }

    /**
     * 图案顺序中第一个不匹配的格子的预期方块；全部匹配时返回 {@link GPHostStructureProblem#NONE}。
     */
    private GPHostStructureProblem diagnosePatternMismatch(GPStructurePattern layout) {
        if (this.level == null) {
            return GPHostStructureProblem.NONE;
        }
        BlockState state = getBlockState();
        Direction facing = state.getValue(AbstractGPHostBlock.FACING);
        int roll = state.getValue(AbstractGPHostBlock.ROLL);
        boolean mirrored = state.getValue(AbstractGPHostBlock.MIRRORED);
        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.up(facing, roll);
        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                this.worldPosition, forwards, up, mirrored,
                master.column(),
                layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    if (layout.isWildcard(symbol)) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(
                            anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (layout.matches(symbol, this.level.getBlockState(pos))) {
                        continue;
                    }
                    return GPHostStructureProblem.expectedBlock(
                            pos.immutable(), expectedBlockFor(layout, symbol));
                }
            }
        }
        return GPHostStructureProblem.NONE;
    }

    /**
     * 某个结构符号对应的默认展示方块：与结构页一致，显式 id 就是它自己，标签取第一个非端口成员；
     * 只剩端口标签时退回候选列表中的第一个方块。
     */
    @Nullable
    private static Block expectedBlockFor(GPStructurePattern layout, char symbol) {
        Block casing = GPStructureBuilder.casingFor(layout, symbol);
        if (casing != null) {
            return casing;
        }
        String key = layout.keyAt(symbol);
        List<ItemStack> candidates = GPStructureCandidates.forKey(key);
        if (!candidates.isEmpty()
                && candidates.getFirst().getItem() instanceof BlockItem item) {
            return item.getBlock();
        }
        return null;
    }

    /**
     * 某状态是否为本模组的能源输出仓之一。
     */
    private static boolean isDynamoBlock(BlockState state) {
        return state.getBlock() instanceof AbstractGPPortBlock port
                && port.kind() == GPPortKind.ENERGY
                && port.mode() == GPPortMode.OUTPUT;
    }

    /**
     * 在方块消失之前，释放机器对外界持有的一切。
     *
     * <p>由方块的 {@code onRemove} 调用，那是绕过其他所有拆除流程的唯一路径：
     * 用镐破坏控制器的玩家永远到不了 {@code invalidateStructure} 或拆除代码。
     * 没有这一步，端口会保留合成运行时施加的频道锁定，归还的端口物品将永久无法编辑。</p>
     */
    public void onBlockRemoved() {
        setChannelsLocked(false);
        this.activeChannel = null;
        this.activeMode = null;
        this.selectedChannel = null;
        if (isGenerator()) {
            clearGeneratorWork();
        }
    }

    /** 主机被拆除时清空产能机器的热值缓存与正在运行的配方。 */
    private void clearGeneratorWork() {
        this.activeRecipe = null;
        this.progress = 0;
        this.maxProgress = 0;
        this.fuelBuffer = 0L;
        this.fuelBufferTotalValue = 0L;
        this.fuelPaused = false;
        this.fuelPauseCheckCooldown = 0;
        this.runCopies = 1;
        this.runCost = BigInteger.ZERO;
        clearRollState();
        this.activeProducts = List.of();
        this.activeProcessingTime = 0;
    }

    /**
     * 丢弃装配而不广播。
     *
     * <p>基类版本会向 32 格内每位玩家广播 {@code multiblock.invalidated}。
     * 机器已通过贴图显示该状态——它变成未建造的样子——因此那条聊天消息只是噪声，
     * 而且在繁忙的机器上会反复触发。基类版本所做的记账在此复现，以免其他东西出错：
     * 清空存储的结构与配方跟踪字段。</p>
     */
    public void invalidateStructure() {
        if (this.structure == null) {
            return;
        }
        boolean recipeFailed = !isGenerator() && this.activeRecipe != null;
        GPAccidentNoticeStore.AccidentDetail structureFailureDetail =
                recipeFailed ? captureAccidentDetail() : null;

        setChannelsLocked(false);
        // 理由与锁定相同：端口仍在世界中，必须恢复为朴素面板，
        // 而这需要在本机仍记得它们时使用位置。
        clearCasingFromPorts();
        this.selectedChannel = null;
        if (!isGenerator()) {
            this.activeChannel = null;
            this.activeMode = null;
        }

        this.structure = null;
        GPStructurePattern layout = GPStructurePatterns.layout(getPatternId());
        this.structureProblem = layout == null
                ? GPHostStructureProblem.NONE : diagnosePatternMismatch(layout);
        if (recipeFailed) {
            structureFailureDetail = structureFailureDetail.withStructureLine(
                    this.structureProblem.describe());
        }
        // 复现基类自己的记账：留下其中任何一项，都会让一台已无形状的机器
        // 继续持有一个已匹配的配方（及其进度）。
        this.lastRecipeSearchVersion = -1;
        this.lastInputSignature = Integer.MIN_VALUE;
        if (!isGenerator()) {
            this.activeRecipe = null;
            this.progress = 0;
            this.maxProgress = 0;
            clearRollState();
        } else {
            // 产能机器保留热值缓存与正在运行的配方，重新成型后继续工作。
            this.fuelPauseCheckCooldown = 0;
        }

        // 失去形状会关闭机器；玩家必须重新打开它。方块状态变化也正是告知玩家的方式，
        // 而不是聊天消息。状态行会说明原因，因此不会读作玩家按下了按钮。
        this.running = false;
        this.stopReason = GPHostStatus.BROKEN_STRUCTURE;
        applyRunningState();
        if (!isGenerator()) {
            // 形状已消失，里面不可能有任何东西在运行。
            this.activeProducts = List.of();
            this.activeProcessingTime = 0;
            broadcastProducts();
        }
        if (recipeFailed) {
            notifyOwnerOfAccident(GPAccidentNoticeStore.AccidentKind.STRUCTURE_FAILURE,
                    structureFailureDetail);
        }
    }

    public boolean dismantle(Player player) {
        return dismantleStructure(player);
    }

    /**
     * 把装配与开关状态镜像到方块上，正是它决定覆盖贴图。
     *
     * <p>三种组合重要，方块状态的 JSON 各映射到一张贴图：未成型无论开关如何都显示未建造外观，
     * 已成型且运行显示空闲，已成型且已关闭显示关闭。</p>
     *
     * <p>一个例外：反应仍在收尾时关闭的机器保持运行外观。按钮已经翻成暂停且不再接新活，
     * 因此贴图是玩家唯一能看出最后一批仍在处理的迹象；该批次完成后它才降到关闭外观。</p>
     *
     * <p>{@code RUNNING} 镜像的是开关而不是合成。这是三种不同状态，而方块状态只容得下其中两种，
     * 因此贴图报告的是玩家瞥一眼最想知道的：机器是否又在工作。
     * 已装配且开机显示空闲外观，已装配且关机显示关闭外观，进行中的合成属于窗口自己的事——
     * 它的状态行与进度条已经说明了。</p>
     *
     * <p>已关闭的机器在其最后一批完成期间保持运行外观，因为工作确实仍在发生。</p>
     */
    private void applyRunningState() {
        if (this.level == null) {
            return;
        }
        boolean formed = isFormed();
        // 开关，加上开关关闭后仍在飞行中的合成。
        boolean running = formed && (this.running || this.activeRecipe != null);
        boolean activeCrafting = this.activeRecipe != null && !(isGenerator() && this.fuelPaused);

        BlockState state = getBlockState();
        BlockState desired = state
                .setValue(AbstractGPHostBlock.FORMED, formed)
                .setValue(AbstractGPHostBlock.RUNNING, running)
                // 合成中正是贴图中间那种外观的用途：已装配且已开机但无事可做读作空闲，
                // 只有活的反应才读作工作中。
                .setValue(AbstractGPHostBlock.CRAFTING, formed && activeCrafting);
        if (desired != state) {
            // 标志 2 是纯粹的客户端同步：不更新邻居，因此机器在拆解自身形状时
            // 不会重入结构扫描。
            this.level.setBlock(this.worldPosition, desired, 2);
        }

        // 由合成状态驱动，而不是由上面的方块状态变化驱动：重载的区块从磁盘恢复主机的状态，
        // 因此比较可能返回相等，而线圈从未被同步。`coilLight` 初值为 null，强制走一遍。
        boolean crafting = desired.getValue(AbstractGPHostBlock.CRAFTING);
        if (this.coilLight == null || this.coilLight != crafting) {
            // 只在真正变化时执行：扫描会遍历结构的每个单元，而本方法从十几个地方被调用，
            // 包括 tick 循环。
            this.coilLight = crafting;
            applyCoilLight(crafting);
        }
    }

    /**
     * 点亮或熄灭已装配结构中的每个线圈。
     *
     * <p>线圈是普通的结构填充物，因此没有东西告诉它们机器何时开始或停止；
     * 否则它们会在每次反应中都冷着。主机是唯一知道合成状态的方块，而它已经为自己的贴图
     * 重算该状态，因此两者由同一处驱动，永远不会互相矛盾。</p>
     *
     * <p>结构之外的线圈不受影响：只有图案放置了线圈的单元才会被访问，
     * 这也避免点亮附近某个装饰性线圈。</p>
     */
    private void applyCoilLight(boolean lit) {
        GPStructurePattern layout = GPStructurePatterns.layout(getPatternId());
        if (this.level == null || layout == null) {
            return;
        }

        BlockState state = getBlockState();
        Direction forwards = GPStructureOrientation.patternForwards(
                state.getValue(AbstractGPHostBlock.FACING));
        Direction up = GPStructureOrientation.up(
                state.getValue(AbstractGPHostBlock.FACING), state.getValue(AbstractGPHostBlock.ROLL));
        boolean mirrored = state.getValue(AbstractGPHostBlock.MIRRORED);

        // 与投影器和形状检查相同的锚点与单元映射。
        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                this.worldPosition, forwards, up, mirrored,
                master.column(),
                layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    if (layout.isWildcard(layout.symbolAt(column, layer, row))) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(
                            anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    BlockState here = this.level.getBlockState(pos);
                    // 哪个方块算"线圈"、如何点亮它，都属于实现细节。
                    applyCoilLamp(pos, here, lit);
                }
            }
        }
    }

    /**
     * 让结构中的一个单元跟随机器状态点亮或熄灭。
     *
     * <p>api 只负责遍历图案并把状态传下来：哪些方块是线圈、用什么属性表示点亮，
     * 都是实现层的方块，api 不该认识它们。默认什么都不做，因此不覆盖它的实现
     * 只表现为"结构里没有会亮的装饰"。</p>
     *
     * @param pos   单元位置
     * @param state 该位置当前的方块状态，调用方已经读过，避免重复查询
     * @param lit   机器此刻是否在运行
     */
    protected void applyCoilLamp(BlockPos pos, BlockState state, boolean lit) {
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        // 重载的区块应在下一 tick 重新确定其装配状态，而不是等满一个周期。
        this.lockRecipe = tag.getBoolean(TAG_LOCK_RECIPE);
        this.lockedRecipeId = tag.contains(TAG_LOCKED_RECIPE)
                ? ResourceLocation.tryParse(tag.getString(TAG_LOCKED_RECIPE))
                : null;
        this.voidOutput = tag.getBoolean(TAG_VOID_OUTPUT);
        this.batchMode = !tag.contains(TAG_BATCH_MODE) || tag.getBoolean(TAG_BATCH_MODE);
        // 缺省表示"开"：该开关存在之前保存的机器从未选择过值，
        // 而隔离行为正是它们一直以来的运行方式。
        this.isolateInput = !tag.contains(TAG_ISOLATE_INPUT) || tag.getBoolean(TAG_ISOLATE_INPUT);
        this.running = tag.getBoolean(TAG_RUNNING);
        this.overclockLimit = tag.contains(TAG_OVERCLOCK_LIMIT)
                ? tag.getInt(TAG_OVERCLOCK_LIMIT)
                : NO_OVERCLOCK_LIMIT;
        this.parallelLimit = tag.contains(TAG_PARALLEL_LIMIT)
                ? tag.getInt(TAG_PARALLEL_LIMIT)
                : ALWAYS_MAX_PARALLEL;
        // 缺省表示一级：层级存在之前保存的机器都是一级形状。
        this.structureTier = tag.contains(TAG_STRUCTURE_TIER)
                ? Math.clamp(tag.getInt(TAG_STRUCTURE_TIER), DEFAULT_STRUCTURE_TIER, MAX_STRUCTURE_TIER)
                : DEFAULT_STRUCTURE_TIER;
        // 飞行中的合成从它停止处恢复。这里只读取身份与计数器——
        // 端口的内容随端口自身保存，而配方要等形状存在后再查一次，
        // 因为此时还没有可供查询的世界。
        this.pendingRecipe = tag.contains(TAG_ACTIVE_RECIPE)
                ? ResourceLocation.tryParse(tag.getString(TAG_ACTIVE_RECIPE))
                : null;
        this.pendingProgress = tag.getInt(TAG_ACTIVE_PROGRESS);
        this.pendingLength = tag.getInt(TAG_ACTIVE_LENGTH);
        this.activeOverclock = tag.getInt(TAG_ACTIVE_OVERCLOCK);
        // 与合成一同保存：载入时记录从配方定义重建，而配方定义不知道当时有多少份在运行，
        // 因此没有它，恢复的并行合成会悄悄退化为按一份计费。
        this.pendingCopies = tag.contains(TAG_ACTIVE_COPIES) ? tag.getInt(TAG_ACTIVE_COPIES) : 1;
        // 暂存到配方重新解析为止：配方究竟有没有概率要到那时才知道，
        // 而在概率功能存在之前保存的合成也没有抽取结果可读。
        this.pendingRolledInputs = GPRecipeRoll.read(tag, TAG_ROLLED_INPUTS);
        this.pendingRolledOutputs = GPRecipeRoll.read(tag, TAG_ROLLED_OUTPUTS);
        this.pendingRolledByExpectation = tag.getBoolean(TAG_ROLLED_BY_EXPECTATION);
        this.pendingChannel = tag.contains(TAG_ACTIVE_CHANNEL) ? tag.getInt(TAG_ACTIVE_CHANNEL) : null;
        this.pendingMode = tag.contains(TAG_ACTIVE_MODE) ? tag.getInt(TAG_ACTIVE_MODE) : null;
        this.fuelBuffer = tag.getLong(TAG_FUEL_BUFFER);
        this.fuelBufferTotalValue = tag.contains(TAG_FUEL_BUFFER_TOTAL)
                ? tag.getLong(TAG_FUEL_BUFFER_TOTAL)
                : this.fuelBuffer;
        this.fuelPaused = tag.getBoolean(TAG_FUEL_PAUSED);
        this.fuelPauseCheckCooldown = this.fuelPaused ? FUEL_PAUSE_CHECK_TICKS : 0;
        // 无条件设置且从不从标签读回：等待是载入所做的事，而不是存档会记录的东西，
        // 旧存档也没有记录它的字段。
        this.settleTicks = SETTLE_TICKS;
        // 载入后必须重新解析形状，而那次扫描不得打开机器。
        this.restoredFromDisk = true;
        this.scanCountdown = 1;
        if (tag.contains("Controller")) {
            this.controllerSlot.deserializeNBT(registries, tag.getCompound("Controller"));
        }
        readCustomName(tag, registries);
        readPlacer(tag);
    }

    private void writePlacer(CompoundTag tag) {
        if (this.placerUuid != null) {
            tag.putString(TAG_PLACER, this.placerUuid.toString());
        }
    }

    private void readPlacer(CompoundTag tag) {
        if (!tag.contains(TAG_PLACER)) {
            this.placerUuid = null;
            return;
        }
        try {
            this.placerUuid = UUID.fromString(tag.getString(TAG_PLACER));
        } catch (RuntimeException exception) {
            this.placerUuid = null;
        }
    }

    /** 摆放这台主机的玩家 UUID；旧存档或非玩家放置时为空。 */
    @Nullable
    public UUID placerUuid() {
        return this.placerUuid;
    }

    /** 记录摆放主机的玩家；仅服务端调用。 */
    public void setPlacerUuid(@Nullable UUID placerUuid) {
        this.placerUuid = placerUuid;
        setChanged();
    }

    private void writeCustomName(CompoundTag tag, HolderLookup.Provider registries) {
        if (this.customName != null) {
            tag.putString(TAG_CUSTOM_NAME, Component.Serializer.toJson(this.customName, registries));
        }
    }

    private void readCustomName(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains(TAG_CUSTOM_NAME)) {
            this.customName = null;
            return;
        }
        try {
            this.customName = Component.Serializer.fromJson(tag.getString(TAG_CUSTOM_NAME), registries);
        } catch (RuntimeException exception) {
            this.customName = null;
        }
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Controller", this.controllerSlot.serializeNBT(registries));
        writeCustomName(tag, registries);
        writePlacer(tag);
        tag.putBoolean(TAG_LOCK_RECIPE, this.lockRecipe);
        if (this.lockedRecipeId != null) {
            tag.putString(TAG_LOCKED_RECIPE, this.lockedRecipeId.toString());
        }
        tag.putBoolean(TAG_VOID_OUTPUT, this.voidOutput);
        tag.putBoolean(TAG_BATCH_MODE, this.batchMode);
        tag.putBoolean(TAG_ISOLATE_INPUT, this.isolateInput);
        tag.putBoolean(TAG_RUNNING, this.running);
        tag.putInt(TAG_OVERCLOCK_LIMIT, this.overclockLimit);
        tag.putInt(TAG_PARALLEL_LIMIT, this.parallelLimit);
        tag.putInt(TAG_STRUCTURE_TIER, this.structureTier);
        if (isGenerator()) {
            tag.putLong(TAG_FUEL_BUFFER, this.fuelBuffer);
            tag.putLong(TAG_FUEL_BUFFER_TOTAL, this.fuelBufferTotalValue);
            tag.putBoolean(TAG_FUEL_PAUSED, this.fuelPaused);
        }
        // 合成的输入在开始时就被取走，因此未保存的合成就是退出游戏会毁掉材料的合成。
        // 按 id 保存而不是按值：配方管理器拥有这些实例，已不存在的配方就该无法恢复。
        if (this.activeRecipe != null) {
            ResourceLocation id = recipeIdOf(this.activeRecipe);
            if (id != null) {
                tag.putString(TAG_ACTIVE_RECIPE, id.toString());
                tag.putInt(TAG_ACTIVE_PROGRESS, this.progress);
                tag.putInt(TAG_ACTIVE_LENGTH, this.maxProgress);
                tag.putInt(TAG_ACTIVE_OVERCLOCK, this.activeOverclock);
                // 当时在运行多少份。保存它是因为单看配方无法知道：
                // 否则恢复的合成只会按一份计费，却以成本的一小部分运行。
                tag.putInt(TAG_ACTIVE_COPIES, Math.max(1, this.runCopies));
                // 抽取结果，理由相同：从配方重建会交出编写的输出，
                // 而不是本次合成实际抽到的输出。
                GPRecipeRoll.write(tag, TAG_ROLLED_INPUTS, this.rolledInputs);
                GPRecipeRoll.write(tag, TAG_ROLLED_OUTPUTS, this.rolledOutputs);
                // 那些用量是否已包含份数。没有它，恢复的合成会把已结算的抽取再缩放一次，
                // 从而多交出一倍的份数。
                tag.putBoolean(TAG_ROLLED_BY_EXPECTATION, this.rolledByExpectation);
                // 本次运行固定的端口。只恢复配方而不恢复它们，会让恢复的合成
                // 从与取走输入时不同的组取用。
                if (this.activeChannel != null) {
                    tag.putInt(TAG_ACTIVE_CHANNEL, this.activeChannel);
                }
                if (this.activeMode != null) {
                    tag.putInt(TAG_ACTIVE_MODE, this.activeMode);
                }
            }
        }
    }

    /**
     * 基类的更新标签只携带进度、成型标志与自己的缓冲，
     * 因此自定义名称必须在此追加，否则客户端界面会一直显示默认名称。
     */
    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        writeCustomName(tag, registries);
        tag.putBoolean(TAG_RUNNING, this.running);
        tag.putInt(TAG_OVERCLOCK_LIMIT, this.overclockLimit);
        tag.putInt(TAG_PARALLEL_LIMIT, this.parallelLimit);
        // 发给客户端，使面板与投影器不必再往返一次就能说出层级；
        // 无论哪种方式形状本身都在服务器端解析。
        tag.putInt(TAG_STRUCTURE_TIER, this.structureTier);
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.handleUpdateTag(tag, registries);
        readCustomName(tag, registries);
        this.running = tag.getBoolean(TAG_RUNNING);
        this.overclockLimit = tag.contains(TAG_OVERCLOCK_LIMIT)
                ? tag.getInt(TAG_OVERCLOCK_LIMIT)
                : NO_OVERCLOCK_LIMIT;
        this.parallelLimit = tag.contains(TAG_PARALLEL_LIMIT)
                ? tag.getInt(TAG_PARALLEL_LIMIT)
                : ALWAYS_MAX_PARALLEL;
        this.structureTier = tag.contains(TAG_STRUCTURE_TIER)
                ? Math.clamp(tag.getInt(TAG_STRUCTURE_TIER), DEFAULT_STRUCTURE_TIER, MAX_STRUCTURE_TIER)
                : DEFAULT_STRUCTURE_TIER;
    }

    // --- 容器视图 -------------------------------------------------------------------------
    //
    // 单槽 Container 视图由基类映射到 controllerSlot，这里只保留单槽上限与朝向限制。

    @Override
    public int getMaxStackSize() {
        return CONTROLLER_SLOT_LIMIT;
    }

    @Override
    public boolean canPlaceItem(int slot, @NotNull ItemStack stack) {
        return true;
    }

    /**
     * 没有面暴露该槽：反应釜只为自己的界面保存控制器，
     * 让它可被访问会让任何管道抽走机器自己的物品。
     */
    @Override
    public int @NotNull [] getSlotsForFace(@NotNull Direction side) {
        return new int[0];
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, @NotNull ItemStack stack, @Nullable Direction side) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, @NotNull ItemStack stack, @NotNull Direction side) {
        return false;
    }

    public @Nullable GPStructure getStructure() {
        return this.structure;
    }

    public boolean isFormed() {
        return this.structure != null && this.level != null
                && this.structure.isFullyLoaded(this.level);
    }

    protected @NotNull Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(AbstractGPHostBlock.FACING)
                ? state.getValue(AbstractGPHostBlock.FACING) : Direction.NORTH;
    }

    protected int roll() {
        BlockState state = getBlockState();
        return state.hasProperty(AbstractGPHostBlock.ROLL)
                ? state.getValue(AbstractGPHostBlock.ROLL) : 0;
    }

    protected boolean mirrored() {
        BlockState state = getBlockState();
        return state.hasProperty(AbstractGPHostBlock.MIRRORED)
                && state.getValue(AbstractGPHostBlock.MIRRORED);
    }

    public void refreshStructure() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (this.structure != null) {
            if (!this.structure.isFullyLoaded(this.level)) {
                return;
            }
            if (this.structure.stillValid(this.level)) {
                this.structure = this.structure.refreshPorts(this.level);
            } else {
                invalidateStructure();
            }
        } else {
            formStructure(null);
        }
        onStructureRefreshed();
        this.scanCountdown = structureScanIntervalTicks();
        setChanged();
        syncToClient();
    }

    public boolean formStructure(@Nullable Player player) {
        if (this.level == null || this.level.isClientSide) {
            return false;
        }
        if (isFormed()) {
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("message.goldenparadigm.multiblock.already_formed"), true);
            }
            return true;
        }
        var patternId = getPatternId();
        if (patternId == null) {
            this.structureProblem = GPHostStructureProblem.NONE;
            return false;
        }
        GPStructurePattern pattern = GPStructurePatterns.layout(patternId);
        if (pattern == null) {
            this.structureProblem = GPHostStructureProblem.NONE;
            return false;
        }
        GPStructure matched = GPStructure.match(
                this.level, this.worldPosition, pattern,
                GPStructureOrientation.patternForwards(facing()),
                GPStructureOrientation.up(facing(), roll()), mirrored());
        if (matched == null) {
            this.structureProblem = diagnosePatternMismatch(pattern);
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("message.goldenparadigm.multiblock.unformed"), true);
            }
            return false;
        }
        GPHostStructureProblem problem = validateStructure(matched);
        if (problem != null) {
            this.structureProblem = problem;
            if (player != null && problem.message() != null) {
                player.displayClientMessage(problem.message(), true);
            }
            return false;
        }
        this.structure = matched;
        this.structureProblem = GPHostStructureProblem.NONE;
        this.patternVersion = GPStructurePatterns.getVersion();
        this.structureCheckTick = structureScanIntervalTicks();
        onStructureFormed();
        setChanged();
        syncToClient();
        return true;
    }

    public void reorient() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        this.structure = null;
        onStructureReoriented();
        formStructure(null);
        setChanged();
        syncToClient();
    }

    protected void tickStructureAndRecipe(Level level) {
        if (level.isClientSide) {
            return;
        }
        // 关机且没有在跑配方时不做结构自检与成型检测；玩家重新开机或手动刷新时才恢复检查。
        // 关机后仍在收尾的批次依然需要自检，避免在已经损坏的结构里继续运行。
        boolean selfCheck = this.running || this.activeRecipe != null;
        if (selfCheck) {
            if (this.structure != null) {
                if (!this.structure.isFullyLoaded(level)) {
                    return;
                }
                if (--this.scanCountdown <= 0) {
                    this.scanCountdown = structureScanIntervalTicks();
                    if (!this.structure.stillValid(level)) {
                        invalidateStructure();
                    } else {
                        this.structure = this.structure.refreshPorts(level);
                        onStructureMaintained();
                    }
                }
            } else if (--this.scanCountdown <= 0) {
                this.scanCountdown = structureScanIntervalTicks();
                formStructure(null);
            }
        }
        if (isFormed()) {
            tickRecipe(level);
        }
    }

    protected GPRecipeInput createRecipeInput() {
        return new GPRecipeInput(
                GPRecipeMatcher.snapshotHandlers(getItemInputHandlers()),
                snapshotFluids(getFluidInputHandlers()));
    }

    private static List<FluidStack> snapshotFluids(List<IFluidHandler> handlers) {
        List<FluidStack> pool = new ArrayList<>();
        for (IFluidHandler handler : handlers) {
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack stack = handler.getFluidInTank(tank);
                if (!stack.isEmpty()) {
                    pool.add(stack.copy());
                }
            }
        }
        return pool;
    }

    protected boolean startRecipe(GPMatchedRecipe recipe) {
        if (!canOutput(recipe)) {
            return false;
        }
        this.activeRecipe = recipe;
        this.maxProgress = Math.max(1, recipe.processingTime());
        this.progress = 0;
        // 锁定但尚无目标的机器在这里采纳刚启动的配方，
        // 空闲启动与完成后的无缝接续都经过这里。
        if (this.lockRecipe && this.lockedRecipeId == null) {
            this.lockedRecipeId = recipeIdOf(recipe);
            broadcastRecipeLock();
        }
        setChanged();
        syncToClient();
        return true;
    }


    public int getStoredInputEnergy() {
        long total = 0L;
        for (IEnergyStorage handler : getEnergyInputHandlers()) {
            total += handler.getEnergyStored();
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public int getInputEnergyCapacity() {
        long total = 0L;
        for (IEnergyStorage handler : getEnergyInputHandlers()) {
            total += handler.getMaxEnergyStored();
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    protected void syncToClient() {
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public @NotNull Component getDisplayName() {
        return this.customName != null ? this.customName : Component.translatable(nameKey());
    }

    @Override
    public @NotNull Component getName() {
        return getDisplayName();
    }

    @Nullable
    @Override
    public Component getCustomName() {
        return this.customName;
    }

    @Override
    public boolean hasCustomName() {
        return this.customName != null;
    }

    public void setCustomName(@Nullable Component customName) {
        this.customName = customName;
        setChanged();
        syncToClient();
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return this.controllerSlot.getStackInSlot(0).isEmpty();
    }

    @Override
    public @NotNull ItemStack getItem(int slot) {
        return this.controllerSlot.getStackInSlot(slot);
    }

    @Override
    public @NotNull ItemStack removeItem(int slot, int amount) {
        ItemStack stack = this.controllerSlot.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack split = stack.split(amount);
        this.controllerSlot.setStackInSlot(slot, stack);
        return split;
    }

    @Override
    public @NotNull ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = this.controllerSlot.getStackInSlot(slot);
        this.controllerSlot.setStackInSlot(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, @NotNull ItemStack stack) {
        this.controllerSlot.setStackInSlot(slot, stack);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return this.level != null
                && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D, this.worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.controllerSlot.setStackInSlot(0, ItemStack.EMPTY);
    }
}
