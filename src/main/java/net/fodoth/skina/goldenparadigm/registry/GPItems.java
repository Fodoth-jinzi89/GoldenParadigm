package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.util.GPColorTier;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPBasicChemicalReactorItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPAdvancedChemicalReactorItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPCoalGeneratorItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPPortAssemblyItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPShellFactoryItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.item.GPVacuumCoolerItem;
import net.fodoth.skina.goldenparadigm.impl.common.novel.GPNovelBookItem;
import net.fodoth.skina.goldenparadigm.impl.common.shell.item.GPShellItem;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** 全部物品注册：机壳物品；机器、端口、组件由各自的 register 挂到同一个 {@link #ITEMS} 上。 */
public final class GPItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GoldenParadigm.MODID);

    public static final Map<String, DeferredItem<BlockItem>> CASING_ITEMS;

    public static final DeferredItem<BlockItem> BASIC_REACTOR_ITEM =
            ITEMS.register("chemical_plant_controller",
                    () -> new GPBasicChemicalReactorItem(GPBlocks.BASIC_REACTOR.get(), new Item.Properties()));

    public static final DeferredItem<BlockItem> ADVANCED_REACTOR_ITEM =
            ITEMS.register("advanced_chemical_plant_controller",
                    () -> new GPAdvancedChemicalReactorItem(GPBlocks.ADVANCED_REACTOR.get(), new Item.Properties(),
                            "block.goldenparadigm.shell_pp"));

    public static final DeferredItem<BlockItem> VACUUM_COOLER_ITEM =
            ITEMS.register("vacuum_cooler_controller",
                    () -> new GPVacuumCoolerItem(GPBlocks.VACUUM_COOLER.get(), new Item.Properties(),
                            "block.goldenparadigm.shell_aluminum"));

    public static final DeferredItem<BlockItem> SHELL_FACTORY_ITEM =
            ITEMS.register("shell_factory_controller",
                    () -> new GPShellFactoryItem(GPBlocks.SHELL_FACTORY.get(), new Item.Properties(),
                            "block.goldenparadigm.shell_ulv"));

    public static final DeferredItem<BlockItem> PORT_ASSEMBLY_ITEM =
            ITEMS.register("port_assembly_controller",
                    () -> new GPPortAssemblyItem(GPBlocks.PORT_ASSEMBLY.get(), new Item.Properties(),
                            "block.goldenparadigm.shell_lv"));

    public static final DeferredItem<BlockItem> COAL_GENERATOR_ITEM =
            ITEMS.register("coal_generator_controller",
                    () -> new GPCoalGeneratorItem(GPBlocks.COAL_GENERATOR.get(), new Item.Properties(),
                            "block.goldenparadigm.shell_ulv"));

    static {
        Map<String, DeferredItem<BlockItem>> items = new LinkedHashMap<>();
        for (String id : GPBlocks.CASING_ORDER) {
            GPColorTier tier = GPBlocks.TIER_BY_ID.get(id);
            items.put(id, ITEMS.register(id, () -> tier == null
                    ? new BlockItem(GPBlocks.CASINGS.get(id).get(), new Item.Properties())
                    : new GPShellItem(GPBlocks.CASINGS.get(id).get(), new Item.Properties(), tier)));
        }
        CASING_ITEMS = Collections.unmodifiableMap(items);
    }

    public static final DeferredItem<BlockItem> COIL_COPPER_ITEM =
            ITEMS.registerSimpleBlockItem("coil_copper", GPBlocks.COIL_COPPER);

    public static final DeferredItem<BlockItem> AIRSTONE_FIRM_ITEM =
            ITEMS.registerSimpleBlockItem("airstone_firm", GPBlocks.AIRSTONE_FIRM);
    public static final DeferredItem<BlockItem> AIRSTONE_ITEM =
            ITEMS.registerSimpleBlockItem("airstone", GPBlocks.AIRSTONE);
    public static final DeferredItem<BlockItem> AIRSTONE_FRAGILE_ITEM =
            ITEMS.registerSimpleBlockItem("airstone_fragile", GPBlocks.AIRSTONE_FRAGILE);
    public static final DeferredItem<BlockItem> STEPSTONE_FIRM_ITEM =
            ITEMS.registerSimpleBlockItem("stepstone_firm", GPBlocks.STEPSTONE_FIRM);
    public static final DeferredItem<BlockItem> STEPSTONE_ITEM =
            ITEMS.registerSimpleBlockItem("stepstone", GPBlocks.STEPSTONE);
    public static final DeferredItem<BlockItem> STEPSTONE_FRAGILE_ITEM =
            ITEMS.registerSimpleBlockItem("stepstone_fragile", GPBlocks.STEPSTONE_FRAGILE);

    public static final DeferredItem<Item> WINDREST_JADE_INGOT =
            ITEMS.registerSimpleItem("windrest_jade_ingot");

    public static final DeferredItem<Item> CONTROL_CIRCUIT_BASE =
            ITEMS.registerSimpleItem("control_circuit_base");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_OVERCLOCK_4_2 =
            ITEMS.registerSimpleItem("control_circuit_overclock_4_2");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_PARALLEL_1 =
            ITEMS.registerSimpleItem("control_circuit_parallel_1");
    public static final DeferredItem<Item> CONTROL_CIRCUIT_PARALLEL_4X =
            ITEMS.registerSimpleItem("control_circuit_parallel_4x");

    public static final DeferredItem<Item> PROJECTOR =
            ITEMS.register("projector", () -> new GPProjectorItem(new Item.Properties()));

    public static final DeferredItem<Item> JIZHI_STAFF =
            ITEMS.register("jizhi_staff",
                    () -> new GPJizhiStaffItem(GPJizhiStaffItem.createProperties()));

    public static final ResourceLocation NOVEL_MIDNIGHT_DOG_ID =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "midnight_dog");
    public static final ResourceLocation NOVEL_TIANZHONG_ID =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "tianzhong_zhiguo_2");

    /** 所有小说书共用一个物品 id，具体书本由 stack 上的 NovelId 数据决定。 */
    public static final DeferredItem<Item> NOVEL_BOOK =
            ITEMS.register("novel_book",
                    () -> new GPNovelBookItem(new Item.Properties().stacksTo(1)));

    public static ItemStack novelBook(ResourceLocation novelId, int modelData) {
        return GPNovelBookItem.create(NOVEL_BOOK.get(), novelId, modelData);
    }

    public static final Map<GPPortKind, Map<GPPortMode, Map<GPPortTier, DeferredItem<BlockItem>>>> PORT_ITEMS =
            new EnumMap<>(GPPortKind.class);

    static {
        for (GPPortKind kind : GPPortKind.values()) {
            Map<GPPortMode, Map<GPPortTier, DeferredItem<BlockItem>>> modes = new EnumMap<>(GPPortMode.class);
            GPBlocks.PORT_BLOCKS.get(kind).forEach((mode, tiers) -> {
                Map<GPPortTier, DeferredItem<BlockItem>> tierItems = new EnumMap<>(GPPortTier.class);
                tiers.forEach((tier, block) -> {
                    String name = "gt_port_" + kind.id() + "_" + mode.name().toLowerCase(java.util.Locale.ROOT)
                            + "_" + tier.id();
                    tierItems.put(tier, ITEMS.register(name,
                            () -> new GPPortItem(block.get(), new Item.Properties())));
                });
                modes.put(mode, tierItems);
            });
            PORT_ITEMS.put(kind, modes);
        }
    }

    private GPItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
