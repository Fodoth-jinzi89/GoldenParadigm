package net.fodoth.skina.goldenparadigm.api.multiblock.port;

/**
 * 数量格式化器，由实现侧安装。
 *
 * <p>只有一个方法，签名里不出现任何 mod 类型，因此这个接口本身可以在缺少 AE2 的世界被链接。</p>
 */
public interface IGPPortAmountFormatter {

    /**
     * 把数量写成标签上的文本。
     *
     * @param amount 数量
     * @param item   {@code true} 表示物品，{@code false} 表示流体（以 mB 计）
     * @return 显示用的文本
     */
    String number(long amount, boolean item);
}
