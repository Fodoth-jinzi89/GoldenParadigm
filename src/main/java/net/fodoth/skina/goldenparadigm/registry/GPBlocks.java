package net.fodoth.skina.goldenparadigm.registry;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBlock;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.ctm.CTTypes;
import net.fodoth.skina.goldenparadigm.api.util.GPColorTier;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPBasicChemicalReactorBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPCoalGeneratorBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPAdvancedChemicalReactorBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPPortAssemblyBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPShellFactoryBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.host.be.GPVacuumCoolerBlockBE;
import net.fodoth.skina.goldenparadigm.impl.common.block.GPFragileBlock;
import net.fodoth.skina.goldenparadigm.impl.common.shell.block.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.impl.common.shell.block.GPShellBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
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
     * {@link ICTConnectedBlock}」就够了：模型包装与贴图解析看的是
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

    public static final DeferredBlock<AbstractGPHostBlock> BASIC_REACTOR =
            BLOCKS.register("chemical_plant_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "chemical_reactor", GPBasicChemicalReactorBE::new,
                            GPBlocks.SHELL_PE));

    public static final DeferredBlock<AbstractGPHostBlock> ADVANCED_REACTOR =
            BLOCKS.register("advanced_chemical_plant_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "advanced_chemical_reactor", GPAdvancedChemicalReactorBlockBE::new,
                            GPBlocks.SHELL_PP));

    public static final DeferredBlock<AbstractGPHostBlock> VACUUM_COOLER =
            BLOCKS.register("vacuum_cooler_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "vacuum_cooler", GPVacuumCoolerBlockBE::new,
                            GPBlocks.SHELL_ALUMINUM));

    public static final DeferredBlock<AbstractGPHostBlock> SHELL_FACTORY =
            BLOCKS.register("shell_factory_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "shell_factory", GPShellFactoryBlockBE::new,
                            GPBlocks.SHELL_ULV));

    public static final DeferredBlock<AbstractGPHostBlock> PORT_ASSEMBLY =
            BLOCKS.register("port_assembly_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "port_assembly", GPPortAssemblyBlockBE::new,
                            GPBlocks.SHELL_LV));

    public static final DeferredBlock<AbstractGPHostBlock> COAL_GENERATOR =
            BLOCKS.register("coal_generator_controller",
                    () -> new AbstractGPHostBlock(properties(),
                            "coal_generator", GPCoalGeneratorBlockBE::new,
                            GPBlocks.SHELL_ULV));

    /** 电压机壳的 id 到等级；旧材质与通用仓不在其中，它们没有电压。 */
    static final Map<String, GPColorTier> TIER_BY_ID = buildTierIds();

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
    public static final DeferredBlock<GPShellBlock> SHELL_ULV = CASINGS.get("shell_ulv");
    public static final DeferredBlock<GPShellBlock> SHELL_LV = CASINGS.get("shell_lv");

    /** 端口机壳索引顺序：PE、PP、铝，然后十五级机壳。必须与端口 blockstate 的 casing 索引一致。 */
    public static final List<DeferredBlock<GPShellBlock>> PORT_CASINGS;

    static {
        List<DeferredBlock<GPShellBlock>> all = new ArrayList<>();
        all.add(SHELL_PE);
        all.add(SHELL_PP);
        all.add(SHELL_ALUMINUM);
        for (GPColorTier tier : GPColorTier.values()) {
            all.add(CASINGS.get("shell_" + tier.id()));
        }
        PORT_CASINGS = List.copyOf(all);
    }

    /**
     * 铜线圈的两种连接贴图。
     *
     * <p>连接纹理按方块 id 找 {@code <id>_ctm}，一个方块只能有一张；点亮前后又是两张不同的
     * 底板，所以它们各自注册成一个不放置、不给物品的机壳，由 {@link GPCoilBlock} 按 lit
     * 状态返回。玩家始终只看到、只放置 {@code coil_copper} 本身。</p>
     */
    public static final DeferredBlock<GPShellBlock> COIL_COPPER_UNLIT =
            BLOCKS.register("coil_copper_unlit",
                    () -> new GPShellBlock(properties(), CTTypes.OMNIDIRECTIONAL));

    public static final DeferredBlock<GPShellBlock> COIL_COPPER_LIT =
            BLOCKS.register("coil_copper_lit",
                    () -> new GPShellBlock(properties(), CTTypes.OMNIDIRECTIONAL));

    public static final DeferredBlock<GPCoilBlock> COIL_COPPER =
            BLOCKS.register("coil_copper", () -> new GPCoilBlock(
                    properties().lightLevel(state -> state.getValue(GPCoilBlock.LIT)
                            ? GPCoilBlock.LIT_LIGHT : 0),
                    CTTypes.OMNIDIRECTIONAL,
                    COIL_COPPER_UNLIT.get(), COIL_COPPER_LIT.get()));

    /** 浮空方块与垫脚方块：坚固=黑曜石，普通=石头，易碎=瞬间破坏；均无掉落且空手可采。 */
    public static final DeferredBlock<Block> AIRSTONE_FIRM =
            BLOCKS.register("airstone_firm", () -> new Block(firmBlockProperties()));
    public static final DeferredBlock<Block> AIRSTONE =
            BLOCKS.register("airstone", () -> new Block(normalBlockProperties()));
    public static final DeferredBlock<GPFragileBlock> AIRSTONE_FRAGILE =
            BLOCKS.register("airstone_fragile", () -> new GPFragileBlock(fragileBlockProperties()));
    public static final DeferredBlock<Block> STEPSTONE_FIRM =
            BLOCKS.register("stepstone_firm", () -> new Block(firmBlockProperties()));
    public static final DeferredBlock<Block> STEPSTONE =
            BLOCKS.register("stepstone", () -> new Block(normalBlockProperties()));
    public static final DeferredBlock<GPFragileBlock> STEPSTONE_FRAGILE =
            BLOCKS.register("stepstone_fragile", () -> new GPFragileBlock(fragileBlockProperties()));

    public static final Map<GPPortKind, Map<GPPortMode, Map<GPPortTier, DeferredBlock<AbstractGPPortBlock>>>> PORT_BLOCKS =
            new EnumMap<>(GPPortKind.class);

    static {
        for (GPPortKind kind : GPPortKind.values()) {
            Map<GPPortMode, Map<GPPortTier, DeferredBlock<AbstractGPPortBlock>>> modes = new EnumMap<>(GPPortMode.class);
            for (GPPortMode mode : GPPortMode.values()) {
                Map<GPPortTier, DeferredBlock<AbstractGPPortBlock>> blocks = new EnumMap<>(GPPortTier.class);
                for (GPPortTier tier : GPPortTier.values()) {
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

    private static Map<String, GPColorTier> buildTierIds() {
        Map<String, GPColorTier> map = new LinkedHashMap<>();
        for (GPColorTier tier : GPColorTier.values()) {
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

    private static BlockBehaviour.Properties firmBlockProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(50.0F, 1200.0F)
                .noLootTable();
    }

    private static BlockBehaviour.Properties normalBlockProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(1.5F, 6.0F)
                .noLootTable();
    }

    private static BlockBehaviour.Properties fragileBlockProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.FIRE)
                .instabreak()
                .sound(SoundType.GRASS)
                .ignitedByLava()
                .isRedstoneConductor((state, level, pos) -> false)
                .noLootTable();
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

    public static int tierShellIndex(GPColorTier tier) {
        return TIERED_CASING_OFFSET + tier.ordinal();
    }

    public static Block tierShell(GPColorTier tier) {
        return casingAt(tierShellIndex(tier));
    }

    public static void logSummary() {
        GoldenParadigm.LOGGER.info("[GP-MB] ports registered: {} kinds x {} modes x {} tiers",
                GPPortKind.values().length, GPPortMode.values().length, GPPortTier.values().length);
    }
    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
