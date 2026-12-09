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

/**
 * 进阶反应釜的注册：方块、物品、方块实体与窗口。
 *
 * <p>方块类沿用基础釜的，差异全部在方块实体里；这里只负责给出独立的 id 与类型。</p>
 */
public final class GPAdvancedReactorMultiblock {

    public static final String ID = "advanced_chemical_plant_controller";

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(GoldenParadigm.MODID);
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(GoldenParadigm.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GoldenParadigm.MODID);
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, GoldenParadigm.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<GPMachineMenu>> MENU =
            MENU_TYPES.register("advanced_chemical_reactor", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMachineMenu.create(menuType(), containerId, inventory,
                                    data.readBlockPos())));

    private static MenuType<?> menuType() {
        return MENU.get();
    }

    public static final DeferredBlock<GPMachineBlock> MACHINE =
            BLOCKS.register(ID, () -> new GPMachineBlock(GPMultiblockBlocks.properties(),
                    "advanced_chemical_reactor", GPAdvancedReactorBlockEntity::new,
                    GPMultiblockBlocks.SHELL_PP));

    public static final DeferredItem<BlockItem> MACHINE_ITEM =
            ITEMS.register(ID, () -> new GPAdvancedReactorItem(MACHINE.get(), new Item.Properties(),
                    "block.goldenparadigm.shell_pp"));

    @SuppressWarnings("ConstantConditions")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GPAdvancedReactorBlockEntity>>
            MACHINE_ENTITY = BLOCK_ENTITIES.register(ID,
                    () -> BlockEntityType.Builder.of(
                            GPAdvancedReactorBlockEntity::new, MACHINE.get()).build(null));

    private GPAdvancedReactorMultiblock() {
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        BLOCK_ENTITIES.register(eventBus);
        MENU_TYPES.register(eventBus);
        GPAdvancedReactionRecipes.register(eventBus);
    }
}
