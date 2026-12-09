package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.api.ColorTier;
import net.fodoth.skina.goldenparadigm.multiblock.machine.item.GPBasicChemicalReactorItem;
import net.fodoth.skina.goldenparadigm.multiblock.machine.item.GPAdvancedChemicalReactorItem;
import net.fodoth.skina.goldenparadigm.multiblock.machine.item.GPVacuumCoolerItem;
import net.fodoth.skina.goldenparadigm.multiblock.machine.item.GPShellItem;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.fodoth.skina.goldenparadigm.multiblock.machine.item.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.multiblock.port.item.GPPortItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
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

    static {
        Map<String, DeferredItem<BlockItem>> items = new LinkedHashMap<>();
        for (String id : GPBlocks.CASING_ORDER) {
            ColorTier tier = GPBlocks.TIER_BY_ID.get(id);
            items.put(id, ITEMS.register(id, () -> tier == null
                    ? new BlockItem(GPBlocks.CASINGS.get(id).get(), new Item.Properties())
                    : new GPShellItem(GPBlocks.CASINGS.get(id).get(), new Item.Properties(), tier)));
        }
        CASING_ITEMS = Collections.unmodifiableMap(items);
    }

    public static final DeferredItem<BlockItem> COIL_COPPER_ITEM =
            ITEMS.registerSimpleBlockItem("coil_copper", GPBlocks.COIL_COPPER);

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

    public static final Map<PortKind, Map<PortMode, Map<PortTier, DeferredItem<BlockItem>>>> PORT_ITEMS =
            new EnumMap<>(PortKind.class);

    static {
        for (PortKind kind : PortKind.values()) {
            Map<PortMode, Map<PortTier, DeferredItem<BlockItem>>> modes = new EnumMap<>(PortMode.class);
            GPBlocks.PORT_BLOCKS.get(kind).forEach((mode, tiers) -> {
                Map<PortTier, DeferredItem<BlockItem>> tierItems = new EnumMap<>(PortTier.class);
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
