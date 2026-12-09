package net.fodoth.skina.goldenparadigm.compat.emi;

/**
 * 化学反应页的几何，EMI 与 JEI 渲染器共用。
 *
 * <p>布局转录自 {@code multiblock/gt_multiblock_recipe.png}：输入网格、右侧滚动条、箭头、
 * 输出网格与它自己的滚动条，最后是下方的数字块。</p>
 *
 * <p>槽位间距 18 像素、可见槽框 16 像素，所以 3×3 网格宽 {@code 3 * SLOT}。网格从 {@code y = 6}
 * 开始，箭头在网格上垂直居中。</p>
 */
public final class GPReactionLayout {

    public static final int WIDTH = 180;

    /** 高到让两页正好填满 EMI 的配方列，底部不留缝。 */
    public static final int HEIGHT = 115;

    public static final int COLUMNS = 3;
    public static final int ROWS = 3;
    /** 槽位间距；可见槽框 16 像素，多出的 2 是间隙。 */
    public static final int SLOT = 18;
    public static final int GRID_WIDTH = COLUMNS * SLOT;
    public static final int GRID_HEIGHT = ROWS * SLOT;
    public static final int GRID_Y = 6;

    public static final int INPUT_X = 6;
    public static final int OUTPUT_X = 104;

    /** 滚动条列，紧贴每个网格右侧。 */
    public static final int SCROLLBAR_WIDTH = 10;
    public static final int INPUT_SCROLLBAR_X = INPUT_X + GRID_WIDTH + 2;

    public static final int ARROW_HEIGHT = 17;
    public static final int ARROW_X = INPUT_SCROLLBAR_X + SCROLLBAR_WIDTH + 4;
    public static final int ARROW_Y = GRID_Y + (GRID_HEIGHT - ARROW_HEIGHT) / 2;

    /** 网格下方的数字块。 */
    public static final int TEXT_X = 6;
    public static final int TEXT_Y = 70;
    public static final int LINE_HEIGHT = 11;

    private GPReactionLayout() {
    }

    /** 单侧一次可见的槽位。 */
    public static int pageSize() {
        return COLUMNS * ROWS;
    }

    /** 给定条目数需要几页；永远至少一页，空的一侧也能渲染。 */
    public static int pageCount(int stacks) {
        return Math.max(1, (stacks + pageSize() - 1) / pageSize());
    }
}
