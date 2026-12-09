package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.fodoth.skina.goldenparadigm.multiblock.machine.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.port.inventory.GPPortMenu;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 全部菜单类型注册；具体菜单由各机器与端口的 register 挂到同一个 {@link #MENU_TYPES} 上。 */
public final class GPMenus {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, GoldenParadigm.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> BASIC_REACTOR =
            MENU_TYPES.register("chemical_reactor", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            new GPMultiblockMenu(containerId, inventory, data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> ADVANCED_REACTOR =
            MENU_TYPES.register("advanced_chemical_reactor", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMultiblockMenu.create(advancedMenuType(), containerId, inventory,
                                    data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> VACUUM_COOLER =
            MENU_TYPES.register("vacuum_cooler", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMultiblockMenu.create(vacuumMenuType(), containerId, inventory,
                                    data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPPortMenu>> PORT =
            MENU_TYPES.register("gt_port", () -> IMenuTypeExtension.create(
                    (id, inventory, data) -> new GPPortMenu(id, inventory,
                            data.readBlockPos(), data.readEnum(PortKind.class),
                            data.readVarInt())));
    private static MenuType<?> advancedMenuType() {
        return ADVANCED_REACTOR.get();
    }

    private static MenuType<?> vacuumMenuType() {
        return VACUUM_COOLER.get();
    }

    private GPMenus() {
    }

    public static void register(IEventBus modBus) {
        MENU_TYPES.register(modBus);
    }
}
