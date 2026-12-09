package net.fodoth.skina.goldenparadigm.multiblock;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.api.ColorTier;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.fodoth.skina.goldenparadigm.multiblock.block.ShellBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlock;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlockEntity;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 多方块部件注册表：机壳、端口、线圈与控制电路。
 *
 * <p>机壳本身由 {@link GPBlocks} 注册；这里只按端口 blockstate 需要的顺序重新排列它们，
 * 并注册端口、线圈和 GUI 用的控制电路。</p>
 */
public final class GPMultiblockBlocks {

    public static final DeferredBlock<ShellBlock> SHELL_PE = GPBlocks.CASINGS.get("shell_pe");
    public static final DeferredBlock<ShellBlock> SHELL_PP = GPBlocks.CASINGS.get("shell_pp");
    public static final DeferredBlock<ShellBlock> SHELL_ALUMINUM = GPBlocks.CASINGS.get("shell_aluminum");

    /** 端口机壳索引顺序：PE、PP、铝，然后十五级机壳。必须与端口 blockstate 的 casing 索引一致。 */
    public static final List<DeferredBlock<ShellBlock>> CASINGS = buildCasings();

    public static final List<DeferredBlock<ShellBlock>> PORT_CASINGS = CASINGS;

    private static List<DeferredBlock<ShellBlock>> buildCasings() {
        List<DeferredBlock<ShellBlock>> all = new ArrayList<>();
        all.add(SHELL_PE);
        all.add(SHELL_PP);
        all.add(SHELL_ALUMINUM);
        for (ColorTier tier : ColorTier.values()) {
            all.add(GPBlocks.CASINGS.get("shell_" + tier.id()));
        }
        return List.copyOf(all);
    }

    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_YELLOW)
                .strength(2.0F, 6.0F)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops();
    }

    public static int casingIndex(Block casing) {
        for (int index = 0; index < CASINGS.size(); index++) {
            if (CASINGS.get(index).get() == casing) {
                return index;
            }
        }
        return 0;
    }

    public static Block casingAt(int index) {
        return CASINGS.get(Math.clamp(index, 0, CASINGS.size() - 1)).get();
    }

    private static final int TIERED_CASING_OFFSET = 3;

    public static int tierShellIndex(ColorTier tier) {
        return TIERED_CASING_OFFSET + tier.ordinal();
    }

    public static Block tierShell(ColorTier tier) {
        return casingAt(tierShellIndex(tier));
    }

    public static final DeferredBlock<GPCoilBlock> COIL_COPPER =
            GPBlocks.BLOCKS.register("coil_copper", () -> new GPCoilBlock(properties()));
    public static final DeferredItem<BlockItem> COIL_COPPER_ITEM =
            GPBlocks.ITEMS.registerSimpleBlockItem("coil_copper", COIL_COPPER);

    public static final DeferredItem<Item> CONTROL_CIRCUIT_BASE =
            GPBlocks.ITEMS.registerSimpleItem("control_circuit_base");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_OVERCLOCK_4_2 =
            GPBlocks.ITEMS.registerSimpleItem("control_circuit_overclock_4_2");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_PARALLEL_1 =
            GPBlocks.ITEMS.registerSimpleItem("control_circuit_parallel_1");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_PARALLEL_4X =
            GPBlocks.ITEMS.registerSimpleItem("control_circuit_parallel_4x");

    /** 投影仪：右键主机切换预览，潜行右键按背包机壳补全结构。 */
    public static final DeferredItem<Item> PROJECTOR =
            GPBlocks.ITEMS.register("projector",
                    () -> new net.fodoth.skina.goldenparadigm.multiblock.item.GPProjectorItem(
                            new Item.Properties()));

    public static final Map<PortKind, Map<PortMode, Map<PortTier, DeferredBlock<GPPortBlock>>>> PORT_BLOCKS =
            new EnumMap<>(PortKind.class);
    public static final Map<PortKind, Map<PortMode, Map<PortTier, DeferredItem<BlockItem>>>> PORT_ITEMS =
            new EnumMap<>(PortKind.class);

    public static DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<GPPortBlockEntity>> PORT_ENTITY;

    static {
        for (PortKind kind : PortKind.values()) {
            Map<PortMode, Map<PortTier, DeferredBlock<GPPortBlock>>> modes = new EnumMap<>(PortMode.class);
            Map<PortMode, Map<PortTier, DeferredItem<BlockItem>>> items = new EnumMap<>(PortMode.class);
            for (PortMode mode : PortMode.values()) {
                Map<PortTier, DeferredBlock<GPPortBlock>> blocks = new EnumMap<>(PortTier.class);
                Map<PortTier, DeferredItem<BlockItem>> tierItems = new EnumMap<>(PortTier.class);
                for (PortTier tier : PortTier.values()) {
                    String name = "gt_port_" + kind.id() + "_" + mode.name().toLowerCase(java.util.Locale.ROOT)
                            + "_" + tier.id();
                    DeferredBlock<GPPortBlock> block = GPBlocks.BLOCKS.register(name,
                            () -> new GPPortBlock(properties(), kind, mode, tier));
                    blocks.put(tier, block);
                    tierItems.put(tier, GPBlocks.ITEMS.register(name,
                            () -> new GPPortItem(block.get(), new Item.Properties())));
                }
                modes.put(mode, blocks);
                items.put(mode, tierItems);
            }
            PORT_BLOCKS.put(kind, modes);
            PORT_ITEMS.put(kind, items);
        }
    }

    private GPMultiblockBlocks() {
    }

    // DataFixer 类型传 null 是原版的约定：这个 BlockEntity 没有数据修复 schema，
    // 构造器本身接受 null，而签名被默认注解标成了非空。（构造器内部对 null 有分支处理。）
    @SuppressWarnings("null")
    public static void register(IEventBus eventBus) {
        PORT_ENTITY = GPBlocks.BLOCK_ENTITIES.register("gt_port",
                () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                                GPPortBlockEntity::new,
                                PORT_BLOCKS.values().stream()
                                        .flatMap(modes -> modes.values().stream())
                                        .flatMap(tiers -> tiers.values().stream())
                                        .map(DeferredBlock::get)
                                        .toArray(Block[]::new))
                        .build(null));
    }

    public static void logSummary() {
        GoldenParadigm.LOGGER.info("[GP-MB] ports registered: {} kinds x {} modes x {} tiers",
                PortKind.values().length, PortMode.values().length, PortTier.values().length);
    }
}
