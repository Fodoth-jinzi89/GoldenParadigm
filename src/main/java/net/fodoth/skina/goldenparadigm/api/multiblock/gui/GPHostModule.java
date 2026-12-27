package net.fodoth.skina.goldenparadigm.api.multiblock.gui;

/**
 * 多方块主机窗口提供的可选控制模块。
 *
 * <p>每台机器在窗口里声明自己拥有的模块；缺失的模块不绘制也不占位，因此按钮会自动向左收拢、
 * 侧栏也不会留空。追加新模块时只需在这里登记，并让需要的机器把它放进 {@code modules()}。</p>
 */
public enum GPHostModule {

    /** 锁定配方按钮（四个附加按钮之一）。 */
    LOCK_RECIPE,
    /** 溢出销毁按钮。 */
    VOID_OUTPUT,
    /** 批量模式按钮。 */
    BATCH_MODE,
    /** 输入隔离按钮。 */
    ISOLATE_INPUT,
    /** 超频侧栏。 */
    OVERCLOCK,
    /** 并行侧栏。 */
    PARALLEL;

    /** 前四个模块是第一行从左到右排列的附加按钮。 */
    public boolean isAddonButton() {
        return ordinal() <= ISOLATE_INPUT.ordinal();
    }

    /** 后两个模块是附在面板右侧的侧栏。 */
    public boolean isSidebar() {
        return !isAddonButton();
    }
}
