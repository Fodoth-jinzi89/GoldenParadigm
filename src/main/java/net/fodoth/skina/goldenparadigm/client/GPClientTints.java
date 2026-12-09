package net.fodoth.skina.goldenparadigm.client;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * 给灰度美术的部件上色。
 *
 * <p>控制电路和端口电压环共用一张灰度图，颜色在绘制时相乘。这正是同一张端口贴图
 * 能服务十五个电压等级的原因：模型只指定一张环图，颜色来自方块注册时的等级。</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPClientTints {

    private static final int CONTROL_CIRCUIT_BASE_TINT = 0xFFC9C9C9;
    private static final int CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT = 0xFF90CCF8;
    private static final int CONTROL_CIRCUIT_PARALLEL_1_TINT = 0xFF74CD80;
    /** 4× 并行与 1× 同属并行一族，共用绿色。 */
    private static final int CONTROL_CIRCUIT_PARALLEL_4X_TINT = CONTROL_CIRCUIT_PARALLEL_1_TINT;

    /** 模型 tint index 0 是电压环。 */
    private static final int TINT_RING = 0;

    private GPClientTints() {
    }

    /**
     * 电压环的染色值。
     *
     * <p>MAX 返回白色：它的环是自带颜色的动画贴图，染色会把它压暗并把某一瞬间的光谱
     * 烘进网格里（网格只建一次）。{@code fixedColour} 正好就是那个平的白色。</p>
     */
    private static int tintOf(PortTier tier) {
        return 0xFF000000 | tier.colours().fixedColour();
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_BASE_TINT : 0xFFFFFFFF,
                GPMultiblockBlocks.CONTROL_CIRCUIT_BASE.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_OVERCLOCK_4_2_TINT : 0xFFFFFFFF,
                GPMultiblockBlocks.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_1_TINT : 0xFFFFFFFF,
                GPMultiblockBlocks.CONTROL_CIRCUIT_PARALLEL_1.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? CONTROL_CIRCUIT_PARALLEL_4X_TINT : 0xFFFFFFFF,
                GPMultiblockBlocks.CONTROL_CIRCUIT_PARALLEL_4X.get());

        // 每个端口物品各注册一次，颜色是它自己等级的常量，不是每帧查表。
        GPMultiblockBlocks.PORT_ITEMS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, item) -> event.register(
                                (stack, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                item.get()))));
    }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        GPMultiblockBlocks.PORT_BLOCKS.values().forEach(modes ->
                modes.values().forEach(tiers ->
                        tiers.forEach((tier, block) -> event.register(
                                (state, level, pos, tintIndex) -> tintIndex == TINT_RING
                                        ? tintOf(tier) : 0xFFFFFFFF,
                                block.get()))));
    }
}
