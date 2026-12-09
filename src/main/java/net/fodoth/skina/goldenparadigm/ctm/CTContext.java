package net.fodoth.skina.goldenparadigm.ctm;

/**
 * 一个面上哪些邻居与它连通。
 *
 * <p>八个标志位处在「这个面自己的 UV 空间」里，不是世界方向：{@code up} 是玩家看到的贴图上方。
 * 由 {@link ConnectedTextureBehaviour#buildContext} 负责这层换算，所以布局公式永远不需要知道
 * 自己画的是哪个面。</p>
 */
public final class CTContext {

    public static final CTContext EMPTY = new CTContext();

    public boolean up;
    public boolean down;
    public boolean left;
    public boolean right;

    public boolean topLeft;
    public boolean topRight;
    public boolean bottomLeft;
    public boolean bottomRight;
}
