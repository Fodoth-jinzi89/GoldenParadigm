package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每台机器当前反应的产物，以服务端最后一次发送的内容为准。
 *
 * <p>纯数据：服务端解析配方后把算好的数字交出来，GUI 只负责画。这样屏幕不依赖任何配方类，
 * 显示的数值也必然就是机器实际在跑的那一份。</p>
 */
public final class GPRecipeProduct {

    private static final Map<Long, List<GPRecipeProductLine>> PRODUCTS = new ConcurrentHashMap<>();

    private GPRecipeProduct() {
    }

    public static void put(long pos, List<GPRecipeProductLine> lines) {
        if (lines.isEmpty()) {
            PRODUCTS.remove(pos);
        } else {
            PRODUCTS.put(pos, List.copyOf(lines));
        }
    }

    public static List<GPRecipeProductLine> get(long pos) {
        return PRODUCTS.getOrDefault(pos, List.of());
    }
}
