package net.fodoth.skina.goldenparadigm.multiblock;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.ctm.CTTypes;
import net.fodoth.skina.goldenparadigm.multiblock.block.ShellBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 方块与物品，以及展示它们的创造栏。 */
public final class GPBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GoldenParadigm.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GoldenParadigm.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GoldenParadigm.MODID);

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
    private static final List<String> CASING_ORDER = List.of(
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

    public static final Map<String, DeferredBlock<ShellBlock>> CASINGS;
    public static final Map<String, DeferredItem<BlockItem>> CASING_ITEMS;

    static {
        Map<String, DeferredBlock<ShellBlock>> blocks = new LinkedHashMap<>();
        Map<String, DeferredItem<BlockItem>> items = new LinkedHashMap<>();
        for (String id : CASING_ORDER) {
            DeferredBlock<ShellBlock> block = BLOCKS.register(id,
                    () -> new ShellBlock(casingProperties(), CTTypes.OMNIDIRECTIONAL));
            blocks.put(id, block);
            items.put(id, ITEMS.registerSimpleBlockItem(id, block));
        }
        CASINGS = Collections.unmodifiableMap(blocks);
        CASING_ITEMS = Collections.unmodifiableMap(items);
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm"))
                    .icon(() -> new ItemStack(CASING_ITEMS.get("shell_pp").get()))
                    // 通用仓只给结构页的替换列表当占位用，不摆进创造栏。
                    .displayItems((parameters, output) -> CASING_ITEMS.forEach((id, item) -> {
                        if (!id.startsWith("port_placeholder_")) {
                            output.accept(item.get());
                        }
                    }))
                    .build());

    private GPBlocks() {
    }

    private static BlockBehaviour.Properties casingProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_GRAY)
                .strength(3.0F, 6.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.STONE);
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
