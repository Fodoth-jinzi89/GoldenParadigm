package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.client.gui.components.EditBox;
import org.jetbrains.annotations.Nullable;

/**
 * 一个侧栏：自己的展开状态，自己的输入框。
 *
 * <p>两个侧栏共用图案与布局，因此共用绘制代码；只有图标、两行文字与它们编辑的数字不同。
 * 按侧栏保存动画尺寸，才能一次只展开一个，参考行为也是如此。</p>
 *
 * <p>尺寸上下限与展开速度也留在这里：它们是侧栏自己的几何，宿主窗口只负责摆放。</p>
 */
public final class GPSidePane {

    /** 折叠标签的尺寸，也是展开动画的起点。 */
    public static final int SIDEBAR_MIN_WIDTH = 22;
    public static final int SIDEBAR_MIN_HEIGHT = 26;
    /** 完全展开后的尺寸，也是展开动画的终点。 */
    public static final int SIDEBAR_MAX_WIDTH = 62;
    public static final int SIDEBAR_MAX_HEIGHT = 41;
    /** 每帧像素数，与参考面板自身的展开速度一致。 */
    public static final int SIDEBAR_EXPAND_SPEED = 8;

    public boolean open;
    public boolean fullyOpen;
    public int width = SIDEBAR_MIN_WIDTH;
    public int height = SIDEBAR_MIN_HEIGHT;
    @Nullable
    public EditBox field;
    /** 输入框，加上已发给服务器但尚未读回的值。 */
    @Nullable
    public GPEchoField echo;

    public void step() {
        if (this.open) {
            this.width = Math.min(SIDEBAR_MAX_WIDTH, this.width + SIDEBAR_EXPAND_SPEED);
            this.height = Math.min(SIDEBAR_MAX_HEIGHT, this.height + SIDEBAR_EXPAND_SPEED);
        } else {
            this.width = Math.max(SIDEBAR_MIN_WIDTH, this.width - SIDEBAR_EXPAND_SPEED);
            this.height = Math.max(SIDEBAR_MIN_HEIGHT, this.height - SIDEBAR_EXPAND_SPEED);
        }
        this.fullyOpen = this.open
                && this.width == SIDEBAR_MAX_WIDTH
                && this.height == SIDEBAR_MAX_HEIGHT;
    }

    public boolean collapsed() {
        return this.width == SIDEBAR_MIN_WIDTH && this.height == SIDEBAR_MIN_HEIGHT;
    }
}
