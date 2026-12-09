package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.ctm.CTTypes;
import net.fodoth.skina.goldenparadigm.multiblock.api.ColorTier;
import net.fodoth.skina.goldenparadigm.multiblock.machine.block.GPBasicChemicalReactorBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPBasicChemicalReactorBE;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPAdvancedChemicalReactorBlockBE;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPVacuumCoolerBlockBE;
import net.fodoth.skina.goldenparadigm.multiblock.machine.block.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.block.GPShellBlock;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.fodoth.skina.goldenparadigm.multiblock.port.block.GPPortBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 全部方块注册：机壳。机器、线圈与端口由各自的 register 挂到同一个 {@link #BLOCKS} 上。 */
public final class GPBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GoldenParadigm.MODID);

    /**
     * 全部机壳，顺序就是创造栏里的顺序：先是通用仓，然后是十五级电压机壳，最后是三种旧材质。
     *
     * <p>顺序只决定创造栏的排列。注册一种机壳依然是「实现
     * {@link net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock}」就够了：模型包装与贴图解析看的是
     * 方块注册表，不是这张表。</p>
     *
     * <p>id 沿用旧模组是有意的，因为机壳绘制的贴图由 id 推导——
     * {@code shell_ulv} 画 {@code block/shell_ulv}，连接图纸找 {@code block/shell_ulv_ctm}。</p>
     */
    static final List<String> CASING_ORDER = List.of(
            // 通用仓
            "port_placeholder_any_input",
            "port_placeholder_any_output",
            "port_placeholder_item_input",
            "port_placeholder_item_output",
            "port_placeholder_fluid_input",
            "port_placeholder_fluid_output",
            "port_placeholder_energy_input",
            "port_placeholder_energy_output",
            "port_placeholder_chemical_input",
            "port_placeholder_chemical_output",
            "port_placeholder_essentia_input",
            "port_placeholder_essentia_output",
            "port_placeholder_general_input",
            "port_placeholder_general_output",
            // 十五级电压机壳
            "shell_ulv",
            "shell_lv",
            "shell_mv",
            "shell_hv",
            "shell_ev",
            "shell_iv",
            "shell_luv",
            "shell_zpm",
            "shell_uv",
            "shell_uhv",
            "shell_uev",
            "shell_uiv",
            "shell_umv",
            "shell_uxv",
            "shell_max",
            // 旧材质
            "shell_pe",
            "shell_pp",
            "shell_aluminum");

    public static final Map<String, DeferredBlock<GPShellBlock>> CASINGS;

    public static final DeferredBlock<GPBasicChemicalReactorBlock> BASIC_REACTOR =
            BLOCKS.register("chemical_plant_controller",
                    () -> new GPBasicChemicalReactorBlock(properties(),
                            "chemical_reactor", GPBasicChemicalReactorBE::new,
                            GPBlocks.SHELL_PE));

    public static final DeferredBlock<GPBasicChemicalReactorBlock> ADVANCED_REACTOR =
            BLOCKS.register("advanced_chemical_plant_controller",
                    () -> new GPBasicChemicalReactorBlock(properties(),
                            "advanced_chemical_reactor", GPAdvancedChemicalReactorBlockBE::new,
                            GPBlocks.SHELL_PP));

    public static final DeferredBlock<GPBasicChemicalReactorBlock> VACUUM_COOLER =
            BLOCKS.register("vacuum_cooler_controller",
                    () -> new GPBasicChemicalReactorBlock(properties(),
                            "vacuum_cooler", GPVacuumCoolerBlockBE::new,
                            GPBlocks.SHELL_ALUMINUM));

    /** 电压机壳的 id 到等级；旧材质与通用仓不在其中，它们没有电压。 */
    static final Map<String, ColorTier> TIER_BY_ID = buildTierIds();

    static {
        Map<String, DeferredBlock<GPShellBlock>> blocks = new LinkedHashMap<>();
        for (String id : CASING_ORDER) {
            blocks.put(id, BLOCKS.register(id,
                    () -> new GPShellBlock(casingProperties(), CTTypes.OMNIDIRECTIONAL)));
        }
        CASINGS = Collections.unmodifiableMap(blocks);
    }

    public static final DeferredBlock<GPShellBlock> SHELL_PE = CASINGS.get("shell_pe");
    public static final DeferredBlock<GPShellBlock> SHELL_PP = CASINGS.get("shell_pp");
    public static final DeferredBlock<GPShellBlock> SHELL_ALUMINUM = CASINGS.get("shell_aluminum");

    /** 端口机壳索引顺序：PE、PP、铝，然后十五级机壳。必须与端口 blockstate 的 casing 索引一致。 */
    public static final List<DeferredBlock<GPShellBlock>> PORT_CASINGS;

    static {
        List<DeferredBlock<GPShellBlock>> all = new ArrayList<>();
        all.add(SHELL_PE);
        all.add(SHELL_PP);
        all.add(SHELL_ALUMINUM);
        for (ColorTier tier : ColorTier.values()) {
            all.add(CASINGS.get("shell_" + tier.id()));
        }
        PORT_CASINGS = List.copyOf(all);
    }

    public static final DeferredBlock<GPCoilBlock> COIL_COPPER =
            BLOCKS.register("coil_copper", () -> new GPCoilBlock(properties()));

    public static final Map<PortKind, Map<PortMode, Map<PortTier, DeferredBlock<GPPortBlock>>>> PORT_BLOCKS =
            new EnumMap<>(PortKind.class);

    static {
        for (PortKind kind : PortKind.values()) {
            Map<PortMode, Map<PortTier, DeferredBlock<GPPortBlock>>> modes = new EnumMap<>(PortMode.class);
            for (PortMode mode : PortMode.values()) {
                Map<PortTier, DeferredBlock<GPPortBlock>> blocks = new EnumMap<>(PortTier.class);
                for (PortTier tier : PortTier.values()) {
                    String name = "gt_port_" + kind.id() + "_" + mode.name().toLowerCase(java.util.Locale.ROOT)
                            + "_" + tier.id();
                    blocks.put(tier, BLOCKS.register(name,
                            () -> new GPPortBlock(properties(), kind, mode, tier)));
                }
                modes.put(mode, blocks);
            }
            PORT_BLOCKS.put(kind, modes);
        }
    }

    private GPBlocks() {
    }

    private static Map<String, ColorTier> buildTierIds() {
        Map<String, ColorTier> map = new LinkedHashMap<>();
        for (ColorTier tier : ColorTier.values()) {
            map.put("shell_" + tier.id(), tier);
        }
        return Collections.unmodifiableMap(map);
    }

    private static BlockBehaviour.Properties casingProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_GRAY)
                .strength(3.0F, 6.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.STONE);
    }

    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_YELLOW)
                .strength(2.0F, 6.0F)
                .sound(SoundType.STONE)
                .requiresCorrectToolForDrops();
    }

    public static int casingIndex(Block casing) {
        for (int index = 0; index < PORT_CASINGS.size(); index++) {
            if (PORT_CASINGS.get(index).get() == casing) {
                return index;
            }
        }
        return 0;
    }

    public static Block casingAt(int index) {
        return PORT_CASINGS.get(Math.clamp(index, 0, PORT_CASINGS.size() - 1)).get();
    }

    private static final int TIERED_CASING_OFFSET = 3;

    public static int tierShellIndex(ColorTier tier) {
        return TIERED_CASING_OFFSET + tier.ordinal();
    }

    public static Block tierShell(ColorTier tier) {
        return casingAt(tierShellIndex(tier));
    }

    public static void logSummary() {
        GoldenParadigm.LOGGER.info("[GP-MB] ports registered: {} kinds x {} modes x {} tiers",
                PortKind.values().length, PortMode.values().length, PortTier.values().length);
    }
    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
