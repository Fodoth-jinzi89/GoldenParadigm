package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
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

/** 真空冷冻机的注册。 */
public final class GPVacuumCoolerMultiblock {

    public static final String ID = "vacuum_cooler_controller";

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(GoldenParadigm.MODID);
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(GoldenParadigm.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GoldenParadigm.MODID);
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, GoldenParadigm.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<GPMachineMenu>> MENU =
            MENU_TYPES.register("vacuum_cooler", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMachineMenu.create(menuType(), containerId, inventory,
                                    data.readBlockPos())));

    private static MenuType<?> menuType() {
        return MENU.get();
    }

    public static final DeferredBlock<GPMachineBlock> MACHINE =
            BLOCKS.register(ID, () -> new GPMachineBlock(GPMultiblockBlocks.properties(),
                    "vacuum_cooler", GPVacuumCoolerBlockEntity::new,
                    GPMultiblockBlocks.SHELL_ALUMINUM));

    public static final DeferredItem<BlockItem> MACHINE_ITEM =
            ITEMS.register(ID, () -> new GPVacuumCoolerItem(MACHINE.get(), new Item.Properties(),
                    "block.goldenparadigm.shell_aluminum"));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPVacuumCoolerBlockEntity>>
            MACHINE_ENTITY = BLOCK_ENTITIES.register(ID,
                    () -> BlockEntityType.Builder.of(
                            GPVacuumCoolerBlockEntity::new, MACHINE.get()).build(null));

    private GPVacuumCoolerMultiblock() {
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        BLOCK_ENTITIES.register(eventBus);
        MENU_TYPES.register(eventBus);
        GPVacuumCoolingRecipes.register(eventBus);
    }
}
