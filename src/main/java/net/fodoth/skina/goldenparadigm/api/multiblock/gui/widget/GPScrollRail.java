package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.client.gui.GuiGraphics;

/**
 * 滚动条滑轨，用填充矩形绘制。
 *
 * <p>在用两种形态：端口窗口画带边框的轨道、滑块浮在里面；主机的产物列表画无边框轨道、
 * 滑块与边缘齐平。两者算法相同——内容能放下多少决定滑块占多长，列表滚到多深决定它落在
 * 哪里——只是参数不同。</p>
 *
 * <p>滑轨存面板相对坐标，绘制时告知面板位置，与 {@link GPButton} 遵循同一约定。改成传绝对
 * 像素会让两个调用方打架：端口的绘制回合其位姿尚未平移，主机的列表回合已经平移过，按任一种
 * 约定写死的滑轨在另一种里都会落到屏幕外。</p>
 */
public final class GPScrollRail {

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final int border;
    private final int track;
    private final int marker;
    private final int markerMinHeight;

    private GPScrollRail(int x, int y, int width, int height,
                         int border, int track, int marker, int markerMinHeight) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.border = border;
        this.track = track;
        this.marker = marker;
        this.markerMinHeight = markerMinHeight;
    }

    /**
     * 端口窗口用的带边框滑轨：一圈外框、一条内嵌轨道，滑块内缩两像素绘制。
     */
    public static GPScrollRail bordered(int x, int y, int width, int height,
                                        int borderColour, int trackColour,
                                        int markerColour, int markerMinHeight) {
        return new GPScrollRail(x, y, width, height,
                borderColour, trackColour, markerColour, markerMinHeight);
    }

    /** 主机产物列表用的无边框滑轨。 */
    public static GPScrollRail plain(int x, int y, int width, int height,
                                     int trackColour, int markerColour, int markerMinHeight) {
        return new GPScrollRail(x, y, width, height, 0, trackColour, markerColour, markerMinHeight);
    }

    /** 滑轨宽度，供对整条轨道做命中判定的调用方使用。 */
    public int width() {
        return this.width;
    }

    /** 滑轨高度，供对整条轨道做命中判定的调用方使用。 */
    public int height() {
        return this.height;
    }

    /**
     * 光标是否落在滑轨内，坐标系与绘制一致。
     *
     * <p>点击轨道会把列表跳到该位置，所以点击处理与绘制必须在同一点上认定滑轨的位置，
     * 这和按钮自带命中判定是同一个理由。</p>
     */
    public boolean hits(double mouseX, double mouseY, int panelLeft, int panelTop) {
        int left = panelLeft + this.x;
        int top = panelTop + this.y;
        return mouseX >= left && mouseX < left + this.width
                && mouseY >= top && mouseY < top + this.height;
    }

    /**
     * 一个点落在轨道上的比例。
     *
     * <p>点击处理用它：按在顶上去第一行，按在底下去最后一行。结果被截断，按到边框上也有意义。</p>
     */
    public double fractionAt(double mouseY, int panelTop) {
        int inset = this.border == 0 ? 0 : 1;
        int inner = this.height - inset * 2;
        if (inner <= 0) {
            return 0.0D;
        }
        double progress = (mouseY - (panelTop + this.y + inset)) / (double) inner;
        return Math.clamp(progress, 0.0D, 1.0D);
    }

    /**
     * 绘制滑轨。
     *
     * @param totalRows   内容一共有多少行
     * @param visibleRows 窗口一次显示多少行
     * @param scrollRow   屏幕上第一行
     * @param panelLeft   窗口原点，因为滑轨存的是面板坐标
     * @param panelTop    窗口原点
     */
    public void draw(GuiGraphics graphics, int totalRows, int visibleRows, int scrollRow,
                     int panelLeft, int panelTop) {
        int left = panelLeft + this.x;
        int top = panelTop + this.y;
        int inset = this.border == 0 ? 0 : 1;

        if (this.border != 0) {
            graphics.fill(left, top, left + this.width, top + this.height, this.border);
        }
        graphics.fill(left + inset, top + inset,
                left + this.width - inset, top + this.height - inset, this.track);

        int inner = this.height - inset * 2;
        int total = Math.max(totalRows, visibleRows);
        int size = Math.clamp(Math.round(inner * (float) visibleRows / (float) total),
                Math.min(this.markerMinHeight, inner), inner);
        int travel = inner - size;
        int max = Math.max(0, totalRows - visibleRows);
        int offset = max == 0 ? 0 : Math.round(travel * (float) scrollRow / (float) max);

        int markerX = left + inset + (this.border == 0 ? 0 : 1);
        int markerWidth = this.width - inset * 2 - (this.border == 0 ? 0 : 2);
        int markerY = top + inset + offset;
        graphics.fill(markerX, markerY, markerX + markerWidth, markerY + size, this.marker);
    }
}
