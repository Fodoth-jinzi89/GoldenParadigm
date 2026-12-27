package net.fodoth.skina.goldenparadigm.registry;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 全部创造栏注册。 */
public final class GPCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GoldenParadigm.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goldenparadigm"))
                    .icon(() -> new ItemStack(GPItems.CASING_ITEMS.get("shell_pp").get()))
                    // 通用仓只给结构页的替换列表当占位用，不摆进创造栏；
                    // 主机、仓室、组件各有自己的一栏。
                    .displayItems((parameters, output) -> {
                        GPItems.CASING_ITEMS.forEach((id, item) -> {
                            if (!id.startsWith("port_placeholder_")) {
                                output.accept(item.get());
                            }
                        });
                        output.accept(GPItems.COIL_COPPER_ITEM.get());
                        output.accept(GPItems.AIRSTONE_FIRM_ITEM.get());
                        output.accept(GPItems.AIRSTONE_ITEM.get());
                        output.accept(GPItems.AIRSTONE_FRAGILE_ITEM.get());
                        output.accept(GPItems.STEPSTONE_FIRM_ITEM.get());
                        output.accept(GPItems.STEPSTONE_ITEM.get());
                        output.accept(GPItems.STEPSTONE_FRAGILE_ITEM.get());
                    })
                    .build());

    /** 多方块主机单独一栏，免得和机壳、端口混在一起。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MACHINE_TAB =
            TABS.register("machines",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.machines"))
                            .icon(() -> new ItemStack(GPItems.BASIC_REACTOR_ITEM.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.BASIC_REACTOR_ITEM.get());
                                output.accept(GPItems.ADVANCED_REACTOR_ITEM.get());
                                output.accept(GPItems.VACUUM_COOLER_ITEM.get());
                                output.accept(GPItems.SHELL_FACTORY_ITEM.get());
                                output.accept(GPItems.PORT_ASSEMBLY_ITEM.get());
                                output.accept(GPItems.COAL_GENERATOR_ITEM.get());
                            })
                            .build());

    /** 仓室（端口）单独一栏：按种类、方向、等级排列，读起来就是一张阶梯表。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PORT_TAB =
            TABS.register("ports",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.ports"))
                            .icon(() -> new ItemStack(GPItems.PORT_ITEMS
                                    .get(GPPortKind.ITEM)
                                    .get(GPPortMode.INPUT)
                                    .get(GPPortTier.LV)
                                    .get()))
                            .displayItems((parameters, output) ->
                                    GPItems.PORT_ITEMS.values().forEach(modes ->
                                            modes.values().forEach(tiers ->
                                                    tiers.values().forEach(
                                                            item -> output.accept(item.get())))))
                            .build());

    /** 组件与控件单独一栏：机壳、仓室、主机之外的零碎部件。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> COMPONENT_TAB =
            TABS.register("components",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.components"))
                            .icon(() -> new ItemStack(
                                    GPItems.CONTROL_CIRCUIT_PARALLEL_1.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.CONTROL_CIRCUIT_BASE.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_PARALLEL_1.get());
                                output.accept(GPItems.CONTROL_CIRCUIT_PARALLEL_4X.get());
                            })
                            .build());

    /** 工具单独一栏：投影仪这类不参与机器结构的物品。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TOOL_TAB =
            TABS.register("tools",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.goldenparadigm.tools"))
                            .icon(() -> new ItemStack(GPItems.PROJECTOR.get()))
                            .displayItems((parameters, output) -> {
                                output.accept(GPItems.PROJECTOR.get());
                                output.accept(GPItems.JIZHI_STAFF.get());
                                output.accept(GPItems.novelBook(GPItems.NOVEL_MIDNIGHT_DOG_ID, 1));
                                output.accept(GPItems.novelBook(GPItems.NOVEL_TIANZHONG_ID, 2));
                            })
                            .build());

    private GPCreativeTabs() {
    }

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
    }
}
