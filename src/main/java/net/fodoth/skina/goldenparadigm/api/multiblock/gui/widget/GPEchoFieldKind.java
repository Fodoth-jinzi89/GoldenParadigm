package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

/**
 * 字段文本与其存储值的关系。
 *
 * <p>{@link #TEXT} 原样透传，正合端口模式与频道列表所需：它们只是碰巧在分隔符之间含有
 * 数字，加千位分隔反而是错的。</p>
 */
public enum GPEchoFieldKind {
    TEXT,
    /** 单个整数，带千位分隔显示。 */
    NUMBER,
    /** 单个整数，带可能为 0 的上限，0 表示「无上限」。 */
    NUMBER_CAPPED
}
