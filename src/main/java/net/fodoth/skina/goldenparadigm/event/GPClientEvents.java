package net.fodoth.skina.goldenparadigm.event;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.port.GPPortScreens;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPAdvancedReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPBasicChemicalReactorScreen;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPVacuumCoolerScreen;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端屏幕注册与灰度贴图染色。 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPClientEvents {

    private static final int CONTROL_CIRCUIT_BASE_TINT = 0xFFC9C9C9;
    private static final int CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT = 0xFF90CCF8;
    private static final int CONTROL_CIRCUIT_PARALLEL_1_TINT = 0xFF74CD80;
    /** 4× 并行与 1× 同属并行一族，共用绿色。 */
    private static final int CONTROL_CIRCUIT_PARALLEL_4X_TINT = CONTROL_CIRCUIT_PARALLEL_1_TINT;

    /** 模型 tint index 0 是电压环。 */
    private static final int TINT_RING = 0;

    private GPClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GPMenus.BASIC_REACTOR.get(), GPBasicChemicalReactorScreen::new);
        event.register(GPMenus.ADVANCED_REACTOR.get(), GPAdvancedReactorScreen::new);
        event.register(GPMenus.VACUUM_COOLER.get(), GPVacuumCoolerScreen::new);
        event.register(GPMenus.PORT.get(), GPPortScreens::create);
    }

    /**
     * 电压环的染色值。
     *
     * <p>MAX 返回白色：它的环是自带颜色的动画贴图，染色会把它压暗并把某一瞬间的光谱
     * 烘进网格里（网格只建一次）。{@code fixedColour} 正好就是那个平的白色。</p>
     */
    private static int tintOf(GPPortTier tier) {
        return 0xFF000000 | tier.colours().fixedColour();
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_BASE_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_BASE.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_1_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_PARALLEL_1.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_4X_TINT : 0xFFFFFFFF,
                GPItems.CONTROL_CIRCUIT_PARALLEL_4X.get());

        // 每个端口物品各注册一次，颜色是它自己等级的常量，不是每帧查表。
        GPItems.PORT_ITEMS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, item) -> event.register(
                                (stack, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                item.get()))));
    }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        GPBlocks.PORT_BLOCKS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, block) -> event.register(
                                (state, level, pos, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                block.get()))));
    }
}
