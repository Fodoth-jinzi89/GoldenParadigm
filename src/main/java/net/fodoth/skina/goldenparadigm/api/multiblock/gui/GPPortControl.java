package net.fodoth.skina.goldenparadigm.api.multiblock.gui;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPPortToggleTarget;

/**
 * 端口窗口的可选控制开关模块。
 *
 * <p>端口窗口按 {@code controls()} 的顺序自动在面板右上区域排布：每行两个，坐标从左到右、
 * 从上到下。没有声明的开关不占位，后续开关自动前移。</p>
 */
public enum GPPortControl {

    /** 单格 / 多格堆叠模式开关。 */
    STACK_MODE(GPPortToggleTarget.STACK_MODE),
    /** 穿透（主动 I/O）开关。 */
    ACTIVE(GPPortToggleTarget.ACTIVE),
    /** 通用总成的能源参与开关。 */
    ENERGY_CHANNEL(GPPortToggleTarget.ENERGY_CHANNEL);

    private final GPPortToggleTarget target;

    GPPortControl(GPPortToggleTarget target) {
        this.target = target;
    }

    public GPPortToggleTarget target() {
        return this.target;
    }
}
