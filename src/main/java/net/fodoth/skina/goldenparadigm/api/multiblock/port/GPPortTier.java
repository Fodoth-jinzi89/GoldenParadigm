package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.tier.GPColorTier;

import java.math.BigInteger;

/**
 * 端口可造的九个电压等级。
 *
 * <p>每个等级都是自己的方块与自己的物品，而不是一个方块状态值。这样物品栏里就能把零件叫成
 * “I ULV 输入总线”而不是笼统的“输入总线”：物品不携带方块状态，等级若存在状态里，零件一到手上
 * 就看不见了。</p>
 *
 * <p>枚举顺序与原实现自己的 {@link GPPortTier} 一致，结构扫描正是据此比较。</p>
 */
public enum GPPortTier {

    ULV(GPColorTier.ULV),
    LV(GPColorTier.LV),
    MV(GPColorTier.MV),
    HV(GPColorTier.HV),
    EV(GPColorTier.EV),
    IV(GPColorTier.IV),
    LUV(GPColorTier.LUV),
    ZPM(GPColorTier.ZPM),
    UV(GPColorTier.UV),
    // 已超出原实现自己的阶梯，它止于 IX。这些等级只属于我们：结构扫描会把它们夹到 IX
    // （见 #ami），因为机器按 IX 仓接受的端口终究还是仓，拒绝在它周围成型帮不了任何人。
    UHV(GPColorTier.UHV),
    UEV(GPColorTier.UEV),
    UIV(GPColorTier.UIV),
    UMV(GPColorTier.UMV),
    UXV(GPColorTier.UXV),
    MAX(GPColorTier.MAX);

    /**
     * 该等级在共用阶梯上所处的那一级，它的 id、缩写与颜色都放在那里。
     *
     * <p>用引用而不是拷贝，端口与高等级外壳才不会对 {@code LuV} 叫什么、长什么样产生分歧。</p>
     */
    private final GPColorTier colours;

    GPPortTier(GPColorTier colours) {
        this.colours = colours;
    }

    /** 该级别对应的共用阶梯条目；同名外壳也用它上色。 */
    public GPColorTier colours() {
        return this.colours;
    }

    /** 方块与物品 id 中使用的小写片段。 */
    public String id() {
        return this.colours.id();
    }

    /** 玩家在名称里读到的缩写，例如 {@code ULV}。 */
    public String code() {
        return this.colours.code();
    }

    /**
     * 该等级的颜色 {@code 0xRRGGBB}，不含 alpha 通道。
     *
     * <p>MAX 是例外：它会走遍光谱，所以返回什么取决于当前时刻。这只对文本有用，文本每帧重建——
     * 方块的颜色烘进了模型网格，因此 MAX 的环改用贴图做动画，在这里索取白色。</p>
     */
    public int colour() {
        return this.colours.colour();
    }

    /** 从 1 开始的等级，与 {@link #id()} 及命名规则一致。 */
    public int level() {
        return ordinal() + 1;
    }

    /** 按从 1 开始的等级查表，越界时夹紧到范围内。 */
    public static GPPortTier byLevel(int level) {
        GPPortTier[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, level - 1))];
    }

    // ---- 能量端口的容量与吞吐 ----

    /** 第一级之上每一级所乘的倍数。 */
    private static final BigInteger ENERGY_STEP = BigInteger.valueOf(4);

    /** 端口能存下的满速率输入对应的 tick 数。 */
    private static final int ENERGY_CAPACITY_TICKS = 20;

    /** 最低等级的吞吐，单位 FE/t。 */
    private static final BigInteger ENERGY_BASE_TRANSFER = BigInteger.valueOf(64);

    private static final BigInteger INT_MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    /** 该等级的端口收发 FE/t 数，已按能量 API 的要求截断。 */
    public int energyTransfer() {
        return energyClamp(energyTransferExact());
    }

    /** 同一个数值，但没有上限。 */
    public BigInteger energyTransferExact() {
        return ENERGY_BASE_TRANSFER.multiply(ENERGY_STEP.pow(Math.max(0, level() - 1)));
    }

    /** 该等级的端口能存的 FE。 */
    public int energyCapacity() {
        return energyClamp(energyCapacityExact());
    }

    public BigInteger energyCapacityExact() {
        return energyTransferExact().multiply(BigInteger.valueOf(ENERGY_CAPACITY_TICKS));
    }

    /** 发电机舱室：一半的速率与一半的存储。 */
    public int energyOutputTransfer() {
        return energyClamp(energyOutputTransferExact());
    }

    public BigInteger energyOutputTransferExact() {
        return energyHalve(energyTransferExact());
    }

    public int energyOutputCapacity() {
        return energyClamp(energyOutputCapacityExact());
    }

    public BigInteger energyOutputCapacityExact() {
        return energyHalve(energyCapacityExact());
    }

    private static BigInteger energyHalve(BigInteger value) {
        BigInteger half = value.shiftRight(1);
        return half.signum() <= 0 ? BigInteger.ONE : half;
    }

    private static int energyClamp(BigInteger value) {
        return value.min(INT_MAX).max(BigInteger.ZERO).intValue();
    }

    /**
     * 该等级的物品端口提供的槽位数：等级的平方。
     */
    public int itemSlots() {
        return level() * level();
    }

    /** 每槽的堆叠上限：{@code 64 × 等级}。 */
    public int slotLimit() {
        return 64 * level();
    }

    /** 流体端口提供的储罐数：每级一个。 */
    public int fluidTanks() {
        return level();
    }

    /**
     * 每个储罐的容量：{@code 8000 mB}，每级翻倍。
     *
     * <p>是几何增长而非线性，这样顶级是真正的缓冲，而不是最低级的八倍：8000、16000、32000……
     * 到 2,048,000 mB。</p>
     */
    public int tankCapacity() {
        return 8000 << (level() - 1);
    }

    /**
     * 化学品漏斗提供的储罐数。
     *
     * <p>与流体仓数量相同，两者因此可以互换作结构零件，两个窗口里的“格数”读数含义也一致。</p>
     */
    public int chemicalTanks() {
        return level();
    }

    /**
     * 每个化学品储罐的容量，以 Mekanism 的单位计。
     *
     * <p>是流体仓储罐的十分之一：Mekanism 机器处理化学品与流体时量级相同，而漏斗本就该是两者中
     * 较紧的缓冲。</p>
     */
    public int chemicalTankCapacity() {
        return (8000 << (level() - 1)) / 10;
    }

    /** 要素端口提供的要素储罐数：按同一规则取物品端口的格数。 */
    public int essentiaTanks() {
        return itemSlots();
    }

    /**
     * 每个要素储罐的容量，以要素单位计。
     *
     * <p>严格取物品的那个数字——{@code 64 × 等级}——因为一罐要素本就该装下与一格物品相同的数量，
     * 于是索取“三点该要素”的配方，读起来与索取三块锭的配方一样。</p>
     */
    public int essentiaTankCapacity() {
        return slotLimit();
    }

    // ---- 通用总成：以字节与类型计量 ----

    /** 通用总成在 ULV 的基础字节数：一千字节。 */
    private static final long GENERAL_BASE_BYTES = 1024L;

    /**
     * 该等级通用总成的标称字节目标：{@code 1k × 4^(level-1)}。
     *
     * <p>每级乘四而不是乘二：总成一次替代五个独立仓，所以每一级必须换回不止一个仓的容量。</p>
     *
     * <p>这不是零件实际能装的量。一格是 {@code int} 宽，因此每格被 {@link #GENERAL_CELL_CEILING}
     * 封顶；{@link #generalBytes()} 是过了这道上限之后仍然成立、且窗口与 tooltip 都引用的数字。</p>
     */
    private long generalBytesTarget() {
        return GENERAL_BASE_BYTES << (2 * (level() - 1));
    }

    /**
     * 该等级通用总成能装多少种不同的类型：{@code 4 × 等级}。
     *
     * <p>刻意做成线性，就像 AE 决定一格的类型数而非字节数那样。</p>
     */
    public int generalTypes() {
        return 4 * level();
    }

    /** 通用总成服务多少种 kind，其格子正是在这些 kind 之间切分。 */
    public static final int GENERAL_KINDS = 5;

    /**
     * 其中有多少种以字节计量、因而分到格子。
     *
     * <p>能量是例外：它是按能量表定尺寸的限速存储，而不是字节预算的一份，所以再给它格子只会让一部分
     * 预算花不出去。</p>
     */
    public static final int GENERAL_BYTE_KINDS = 4;

    /**
     * 单格最多能装多少。
     *
     * <p>{@code ItemStackHandler} 与 {@code FluidTank} 都是 {@code int} 宽，所以这是游戏施加的上限
     * 而不是这里选的。只有顶级才会触到它。</p>
     */
    public static final int GENERAL_CELL_CEILING = Integer.MAX_VALUE;

    /**
     * 整个总成的格子数，按字节种类求和：{@code 8 × 等级}。
     *
     * <p>是类型数的两倍，于是每种类型都能跨多格——这才让总成充当缓冲，而不是一排信箱格。MAX 落到
     * 120，每个字节种类三十格。</p>
     */
    public int generalTotalCells() {
        return 8 * level();
    }

    /**
     * 某一 kind 分到的格子数，取自 {@link #generalTotalCells()}。
     *
     * <p>在四个以字节计数的 kind 之间均分，余数从第一个开始一格一格发下去。因此即便只有八格预算，
     * 每个 kind 仍至少有一格——这正是均分的目的，因为一个没有格子的 kind 就是总成完全服务不了的
     * kind。</p>
     *
     * <p>能量不在其中：它不以字节而以 FE 计量，其存储按能量表定尺寸，以便与专用仓对得上。
     * 见 {@link #generalBytes}。</p>
     *
     * @param kindIndex 0 为物品，其后依次是流体、化学品与要素
     */
    public int generalCellsForKind(int kindIndex) {
        int total = generalTotalCells();
        int base = total / GENERAL_BYTE_KINDS;
        int remainder = total % GENERAL_BYTE_KINDS;
        return base + (kindIndex < remainder ? 1 : 0);
    }

    /**
     * 单格能装多少字节。
     *
     * <p>该等级的目标除以总格数，再按 {@link #GENERAL_CELL_CEILING} 封顶。上限在 MAX 生效，那里
     * 目标折算为每格 2.29 G：一格于是只装 2,147,483,647，总成顶到 257.7 G，而不是它想要的 274 G。</p>
     */
    public int generalCellBytes() {
        long perCell = generalBytesTarget() / generalTotalCells();
        return (int) Math.clamp(perCell, 1L, GENERAL_CELL_CEILING);
    }

    /**
     * 该等级的通用总成实际能装多少字节。
     *
     * <p>格子的真实容量，除非被每格上限削小，否则就等于目标。所有读取方——窗口、tooltip 与存储——
     * 都引用这个数字，因此没有一个会承诺零件交付不了的东西。</p>
     */
    public long generalBytes() {
        return (long) generalCellBytes() * generalTotalCells();
    }

    // ---- 主动端口的吞吐 ----

    /** 一次传输步骤需要的 tick 数：ULV 为 80，LV 为 20，之后为 1。 */
    public int reachInterval() {
        return switch (this) {
            case ULV -> 80;
            case LV -> 20;
            default -> 1;
        };
    }

    /**
     * 每步搬运的物品数。
     *
     * <p>ULV 之上每一级是前一级的四倍，起点是一件——LV 与 MV 的步长相同，所以 MV 的搬运量是 LV 的
     * 四倍。IV 比 EV 步长更慢但量更大：每五 tick 64 件，而不是每秒 64 件。</p>
     */
    public int reachItems() {
        return switch (this) {
            case ULV, LV -> 1;
            case MV -> 4;
            case HV -> 16;
            case EV, IV, LUV -> 64;
            case ZPM -> 256;
            case UV -> 1024;
            case UHV -> 4096;
            case UEV -> 16384;
            case UIV -> 65536;
            case UMV -> 262144;
            case UXV -> 1048576;
            case MAX -> Integer.MAX_VALUE;
        };
    }

    /**
     * 每步搬运的流体量，单位 mB。
     *
     * <p>不是物品数字乘一千：高等级给了它们自己的数字，端口正是按这张表做平衡的。</p>
     */
    public int reachFluid() {
        return switch (this) {
            case ULV, LV -> 1000;
            case MV -> 4000;
            case HV -> 16000;
            case EV, IV, LUV -> 64000;
            case ZPM -> 256000;
            case UV -> 1024000;
            case UHV -> 4096000;
            case UEV -> 16384000;
            case UIV -> 65536000;
            case UMV -> 262144000;
            case UXV -> Integer.MAX_VALUE / 2;
            case MAX -> Integer.MAX_VALUE;
        };
    }
}
