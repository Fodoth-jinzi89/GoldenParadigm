package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortMenu;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffMenu;
import net.minecraft.world.InteractionHand;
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

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> SHELL_FACTORY =
            MENU_TYPES.register("shell_factory", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMultiblockMenu.create(shellFactoryMenuType(), containerId, inventory,
                                    data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> PORT_ASSEMBLY =
            MENU_TYPES.register("port_assembly", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMultiblockMenu.create(portAssemblyMenuType(), containerId, inventory,
                                    data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPMultiblockMenu>> COAL_GENERATOR =
            MENU_TYPES.register("coal_generator", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) ->
                            GPMultiblockMenu.create(coalGeneratorMenuType(), containerId, inventory,
                                    data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<AbstractGPPortMenu>> PORT =
            MENU_TYPES.register("gt_port", () -> IMenuTypeExtension.create(
                    (id, inventory, data) -> new GPPortMenu(id, inventory,
                            data.readBlockPos(), data.readEnum(GPPortKind.class),
                            data.readVarInt())));

    public static final DeferredHolder<MenuType<?>, MenuType<GPJizhiStaffMenu>> JIZHI_STAFF =
            MENU_TYPES.register("jizhi_staff", () -> IMenuTypeExtension.create(
                    (containerId, inventory, data) -> new GPJizhiStaffMenu(containerId, inventory,
                            data.readBoolean() ? InteractionHand.OFF_HAND
                                    : InteractionHand.MAIN_HAND)));
    private static MenuType<?> advancedMenuType() {
        return ADVANCED_REACTOR.get();
    }

    private static MenuType<?> vacuumMenuType() {
        return VACUUM_COOLER.get();
    }

    private static MenuType<?> shellFactoryMenuType() {
        return SHELL_FACTORY.get();
    }

    private static MenuType<?> portAssemblyMenuType() {
        return PORT_ASSEMBLY.get();
    }

    private static MenuType<?> coalGeneratorMenuType() {
        return COAL_GENERATOR.get();
    }

    private GPMenus() {
    }

    public static void register(IEventBus modBus) {
        MENU_TYPES.register(modBus);
    }
}
