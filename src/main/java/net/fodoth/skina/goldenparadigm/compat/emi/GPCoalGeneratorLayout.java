package net.fodoth.skina.goldenparadigm.compat.emi;

/**
 * 燃煤发电配方页的几何：火焰、燃料格、动态箭头、余料格与热值文字从左到右排列。
 */
public final class GPCoalGeneratorLayout {

    /** 宽度给热值的展开数字留足空间，例如 {@code 燃料热值：1,000,000 FE} 不换行。 */
    public static final int WIDTH = 230;
    public static final int HEIGHT = 18;

    public static final int FLAME_X = 2;
    public static final int FLAME_Y = 2;
    public static final int FLAME_SIZE = 14;

    public static final int INPUT_X = 18;
    public static final int INPUT_Y = 0;

    public static final int ARROW_X = 40;
    public static final int ARROW_Y = 1;

    public static final int OUTPUT_X = 66;
    public static final int OUTPUT_Y = 0;

    public static final int TEXT_X = 88;
    public static final int TEXT_Y = 5;
    public static final int TEXT_HEIGHT = 10;
    public static final int TEXT_COLOUR = 0x404040;

    /** 以 ULV 动力仓（32 FE/t）为基准换算一份燃料的燃烧 tick 数。 */
    public static long burnTicks(long fuelValue) {
        return Math.max(1L, fuelValue / 32L);
    }

    /** EMI 火焰 / 箭头动画的毫秒周期；越长的燃料保持更久的燃烧动画。 */
    public static int flameMillis(long fuelValue) {
        long millis = burnTicks(fuelValue) * 50L;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(500L, millis));
    }

    /** JEI 动画箭头的 tick 周期，与 EMI 侧一致并保留最短可读时长。 */
    public static int arrowTicks(long fuelValue) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(10L, burnTicks(fuelValue)));
    }

    private GPCoalGeneratorLayout() {
    }
}
