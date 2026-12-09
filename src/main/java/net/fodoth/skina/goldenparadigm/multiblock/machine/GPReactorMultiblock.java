package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers the basic chemical reaction kettle as an {@code avaritia_more_items} multiblock host.
 *
 * <p>This lives in the compat package because {@link GPMachineBlock} extends 原实现的
 * {@code MultiblockHostBlock}. Touching that class without 原实现 installed throws
 * {@code NoClassDefFoundError}, so {@link GoldenParadigm} only calls {@link #register} once the mod
 * is known to be present; the plain {@code GPChemicalReactorBlock} takes over otherwise.</p>
 */
public final class GPReactorMultiblock {

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(GoldenParadigm.MODID);

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(GoldenParadigm.MODID);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GoldenParadigm.MODID);

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, GoldenParadigm.MODID);

    /**
     * The kettle's own screen. The block position travels in the opening packet, which is what
     * {@code useWithoutItem} writes and the factory here reads back to resolve the tile.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<GPMachineMenu>> MENU =
            MENU_TYPES.register("chemical_reactor", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            new GPMachineMenu(containerId, inventory, data.readBlockPos())));

    public static final DeferredBlock<GPMachineBlock> MACHINE =
            BLOCKS.register("chemical_plant_controller",
                    () -> new GPMachineBlock(GPMultiblockBlocks.properties(),
                            "chemical_reactor", GPMachineBlockEntity::new,
                            GPMultiblockBlocks.SHELL_PE));

    public static final DeferredItem<BlockItem> MACHINE_ITEM =
            ITEMS.register("chemical_plant_controller",
                    () -> new GPReactorItem(MACHINE.get(), new Item.Properties()));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPMachineBlockEntity>>
            MACHINE_ENTITY =
            BLOCK_ENTITIES.register(
                    "chemical_plant_controller",
                    () -> BlockEntityType.Builder.of(
                            GPMachineBlockEntity::new,
                            MACHINE.get()
                    ).build(null)
            );

    private GPReactorMultiblock() {
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        BLOCK_ENTITIES.register(eventBus);
        MENU_TYPES.register(eventBus);
    }
}
