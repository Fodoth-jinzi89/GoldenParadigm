package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 端口承载什么，以及它使用哪个图标与哪种存储。
 *
 * <p>端口的 kind 由方块实例固定，而不是由方块状态决定：物品端口只注册一次，永远不会变成流体端口，
 * 所以把 kind 排除在状态之外，可以省掉九个永远不可能改变的属性。</p>
 */
public enum GPPortKind {

    ITEM("item"),
    FLUID("fluid"),
    ENERGY("energy"),
    /**
     * Mekanism 化学品漏斗。
     *
     * <p>独立成一种 kind，而不是 {@link #FLUID} 的变体：化学品是另一套注册表、另一种能力，
     * 两者无法共用一个 handler。美术上叫它漏斗，因为这个名称说的是零件，而不是内容物。</p>
     */
    CHEMICAL("chemical"),
    /**
     * 神秘要素罐。
     *
     * <p>同样是独立的 kind：要素以 {@code Aspect} 寻址，并经由神秘模组自己的传输接口搬运，
     * 除了“有个罐子”这个念头之外与流体毫无共通之处。</p>
     */
    ESSENTIA("essentia"),
    /**
     * 通用总成：一份存储同时承载所有 kind。
     *
     * <p>不是上述任何一种的变体。其他每种只装一样东西，机器的匹配器向每个端口索取那一样；
     * 这个则同时装下全部五种的一小份，就像原实现的全类型存储单元那样。它以字节与类型而非槽位或储罐
     * 计量，窗口汇报的也是这两个数字，而不是格数。</p>
     *
     * <p>追加在最后：{@code writeEnum}/{@code readEnum} 按序数编码，插在上面会让存档或数据包里
     * 已有的每种 kind 重新编号。</p>
     */
    GENERAL("general");

    /** 方块 id 与贴图路径中使用的小写片段。 */
    private final String id;

    GPPortKind(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    /** 该 kind 是否属于本模组扩展，而非原实现也出美术的那种。 */
    public boolean isExtended() {
        return this == CHEMICAL || this == ESSENTIA || this == GENERAL;
    }

    /**
     * 该 kind 的端口能否装要素。
     *
     * <p>用它来问而不是单与 {@code ESSENTIA} 比较：通用总成同时装所有 kind，所以能装要素的端口未必
     * 就是要素端口。写在一处，好过在机器遍历各类型端口的五个地方各重复一次。</p>
     */
    public boolean holdsEssentia() {
        return this == ESSENTIA || this == GENERAL;
    }

    /** 该 kind 的端口能否装化学品。见 {@link #holdsEssentia()}。 */
    public boolean holdsChemical() {
        return this == CHEMICAL || this == GENERAL;
    }

    /** 图标贴图；所有 kind 都使用本模组自己的路径。 */
    public @NotNull ResourceLocation icon() {
        return ResourceLocation.fromNamespaceAndPath("goldenparadigm",
                "block/multiblock/port/input_" + this.id);
    }

    /**
     * 在给定位置查询这个 kind 的标准 NeoForge 能力。
     *
     * <p>只用于物品、流体与能量；化学品和要素由机器直接读端口实体自己的存储，
     * 因为它们不在标准能力表里。</p>
     */
    public @Nullable Object capability(Level level, BlockPos pos) {
        return switch (this) {
            case ITEM -> level.getCapability(
                    Capabilities.ItemHandler.BLOCK, pos, null);
            case FLUID -> level.getCapability(
                    Capabilities.FluidHandler.BLOCK, pos, null);
            case ENERGY -> level.getCapability(
                    Capabilities.EnergyStorage.BLOCK, pos, null);
            default -> null;
        };
    }
}
