package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.util.Mth;

/**
 * 带滚动条的多列网格的公共状态：按行滚动、可见窗口与最大偏移。
 *
 * <p>端口窗口、EMI 配方页与多方块材料页都是「若干列 × 若干可见行 + 右侧滑条」的形状，
 * 只是条目高度（单格/跨格）不同。把行滚动与窗口计算放在这里，三处才能保持一致。</p>
 */
public final class GPStackGrid {

    private final int columns;
    private final int rows;
    private int scrollRow;

    public GPStackGrid(int columns, int rows) {
        this.columns = Math.max(1, columns);
        this.rows = Math.max(1, rows);
    }

    public int columns() {
        return this.columns;
    }

    public int rows() {
        return this.rows;
    }

    public int pageSize() {
        return this.columns * this.rows;
    }

    public int scrollRow() {
        return this.scrollRow;
    }

    public void setScrollRow(int row, int cells) {
        this.scrollRow = Mth.clamp(row, 0, maxScrollRow(cells));
    }

    public void reset() {
        this.scrollRow = 0;
    }

    public int totalRows(int cells) {
        return (Math.max(0, cells) + this.columns - 1) / this.columns;
    }

    public int maxScrollRow(int cells) {
        return Math.max(0, totalRows(cells) - this.rows);
    }

    /** 一格滚轮走一行；返回是否真的移动了。 */
    public boolean scrollBy(int delta, int cells) {
        int target = Mth.clamp(this.scrollRow + delta, 0, maxScrollRow(cells));
        if (target == this.scrollRow) {
            return false;
        }
        this.scrollRow = target;
        return true;
    }

    /** 滑条拖拽：把 0..1 的进度映射到行。 */
    public boolean scrollTo(double progress, int cells) {
        int max = maxScrollRow(cells);
        int target = Mth.clamp((int) Math.round(Mth.clamp(progress, 0.0, 1.0) * max), 0, max);
        if (target == this.scrollRow) {
            return false;
        }
        this.scrollRow = target;
        return true;
    }

    /** 当前窗口的第一个格子下标。 */
    public int windowStart() {
        return this.scrollRow * this.columns;
    }

    /** 当前窗口的最后一个格子（不含）。 */
    public int windowEnd() {
        return windowStart() + pageSize();
    }

    /** 一个下标在窗口内的相对位置；窗口外返回 -1。 */
    public int windowIndex(int cell) {
        int relative = cell - windowStart();
        return relative >= 0 && relative < pageSize() ? relative : -1;
    }
}
