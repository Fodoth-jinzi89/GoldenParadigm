package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 横向能量槽：按固定格数点亮，而不是平滑填充。
 *
 * <p>按美术切分而非按宽度计算：先一格宽的，后面是一串窄格，于是填充就是一排点亮的格子。
 * 主机窗口与端口窗口各自从自己的图集里切同一形状，所以格子的算法放在这里，各窗口只差
 * 坐标与图集。</p>
 *
 * <p>每格占二十分之一，格数即存量比例乘二十再向下取整：百分之七亮一格，百分之九十九亮
 * 十九格。把整段按合适宽度一次绘制，主机的能量槽与端口的才不会一个平滑推进、一个跳格。</p>
 */
public final class GPEnergyTrough {

    /** 能量槽被分成的格数。 */
    public static final int CELLS = 20;
    /** 第一格的宽度。 */
    public static final int FIRST_CELL_WIDTH = 4;
    /** 第一格之后每格的步进。 */
    public static final int CELL_STEP = 3;
    /** 贴图高度，也是能量槽的高度。 */
    public static final int HEIGHT = 11;

    private GPEnergyTrough() {
    }

    /** 一对存量/容量点亮多少格。 */
    public static int litCells(long stored, long capacity) {
        if (capacity <= 0L || stored <= 0L) {
            return 0;
        }
        return (int) Math.min(CELLS, stored * CELLS / capacity);
    }

    /**
     * 画出能量槽点亮的部分。
     *
     * <p>为零时什么都不画：图集里已经带了槽的空框，零宽度绘制本来也是空操作。</p>
     */
    public static void draw(GuiGraphics graphics, ResourceLocation sheet,
                            int x, int y, int spriteU, int spriteV,
                            long stored, long capacity) {
        int cells = litCells(stored, capacity);
        if (cells <= 0) {
            return;
        }
        int width = FIRST_CELL_WIDTH + (cells - 1) * CELL_STEP;
        graphics.blit(sheet, x, y, spriteU, spriteV, width, HEIGHT);
    }
}
