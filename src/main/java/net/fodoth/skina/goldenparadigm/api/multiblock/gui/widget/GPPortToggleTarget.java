package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPPortScreen;

/**
 * 端口上可翻转的开关。
 *
 * <p>本枚举的存在理由是本类不能点名网络包：数据包里的那个 {@code Target} 属于实现层，
 * 因此这里只描述「翻哪个开关」，由子类在 {@link AbstractGPPortScreen#sendPortToggle} 里对应到自己的数据包取值。
 * 顺序与含义与数据包一一对应。</p>
 */
public enum GPPortToggleTarget {
    /** 该端口是否参与机器。 */
    ENABLED,
    /** 每个条目占一格，还是按需跨越多格。 */
    STACK_MODE,
    /** 该端口是否也贯通自己这一面。 */
    ACTIVE,
    /** 总成是否在其通道里算作一个能量仓。 */
    ENERGY_CHANNEL
}
