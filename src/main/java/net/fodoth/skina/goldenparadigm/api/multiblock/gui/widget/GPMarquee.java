package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 放不下时横向滑动的文字。
 *
 * <p>画两遍、相隔一个周期，两段之间留出间隙——长文本因此读起来像一条连续滑过的带子，
 * 而不是出现两份拷贝。放得下的文字直接画在给定位置，短名字就静止不动。</p>
 *
 * <p>偏移取自墙钟，速度与帧率无关；每一圈先停留片刻再移动，每次转回来时开头都可读。</p>
 */
public final class GPMarquee {

    private static final int GAP = 24;
    private static final double PIXELS_PER_SECOND = 28.0D;
    private static final long PAUSE_MILLIS = 1200L;

    private GPMarquee() {
    }

    /**
     * 在 {@code width} 内绘制 {@code text}，过宽时滚动。
     *
     * @param clipped 是否在列边缘裁剪。舍得用裁剪的窗口就开，否则第二份拷贝会溢出到列旁
     *                紧邻的内容上。
     */
    public static void draw(GuiGraphics graphics, Font font, Component text,
                            int x, int y, int width, int colour, boolean clipped) {
        if (font.width(text) <= width) {
            graphics.drawString(font, text, x, y, colour, false);
            return;
        }
        int cycle = font.width(text) + GAP;
        int offset = offset(cycle);
        if (clipped) {
            graphics.enableScissor(x, y, x + width, y + font.lineHeight);
        }
        graphics.drawString(font, text, x - offset, y, colour, false);
        graphics.drawString(font, text, x - offset + cycle, y, colour, false);
        if (clipped) {
            graphics.disableScissor();
        }
    }

    /** 文字已滑到的位置，参数是一整个周期的宽度。 */
    static int offset(int cycle) {
        long lapMillis = Math.max(1L, Math.round(cycle / PIXELS_PER_SECOND * 1000.0D));
        long phase = Util.getMillis() % (PAUSE_MILLIS + lapMillis);
        if (phase < PAUSE_MILLIS) {
            return 0;
        }
        double travelled = (phase - PAUSE_MILLIS) / 1000.0D * PIXELS_PER_SECOND;
        return (int) Math.round(travelled % cycle);
    }
}
