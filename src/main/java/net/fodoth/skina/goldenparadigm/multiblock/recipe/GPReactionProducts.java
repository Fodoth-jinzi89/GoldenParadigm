package net.fodoth.skina.goldenparadigm.multiblock.recipe;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每台机器当前反应的产物，以服务端最后一次发送的内容为准。
 *
 * <p>纯数据：服务端解析配方后把算好的数字交出来，GUI 只负责画。这样屏幕不依赖任何配方类，
 * 显示的数值也必然就是机器实际在跑的那一份。</p>
 */
public final class GPReactionProducts {

    /** 反应的一项输出，附单次合成的产量。 */
    public record Line(GPReactionStack stack, long amountPerCraft, int processingTime) {

        /** 每秒产量，由单次产量与合成耗时换算。 */
        public double perSecond() {
            if (this.processingTime <= 0) {
                return 0.0D;
            }
            return this.amountPerCraft * 20.0D / this.processingTime;
        }
    }

    private static final Map<Long, List<Line>> PRODUCTS = new ConcurrentHashMap<>();

    private GPReactionProducts() {
    }

    public static void put(long pos, List<Line> lines) {
        if (lines.isEmpty()) {
            PRODUCTS.remove(pos);
        } else {
            PRODUCTS.put(pos, List.copyOf(lines));
        }
    }

    public static List<Line> get(long pos) {
        return PRODUCTS.getOrDefault(pos, List.of());
    }
}
