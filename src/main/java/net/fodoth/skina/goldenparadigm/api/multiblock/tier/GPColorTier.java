package net.fodoth.skina.goldenparadigm.api.multiblock.tier;

/**
 * 电压阶梯与每一级的绘制颜色。
 *
 * <p>只保留颜色所需的东西——id 片段、玩家读到的缩写、以及颜色值——这样任何想给等级打标签的地方都能
 * 用它，而不必拖进原实现。{@code GPPortTier} 在这些同级之上补充端口行为，并把颜色委托到这里；
 * 外壳物品则直接使用这个枚举。</p>
 *
 * <p>颜色用普通的 {@code 0xRRGGBB} 而不是 {@code ChatFormatting}，后者只有十六种传统颜色——里面
 * 没有棕色，而 UMV 是棕色。把数字统一收在一处，端口的环、它的名称与外壳的 tooltip 才不会各自漂移。</p>
 */
public enum GPColorTier {

    ULV("ulv", "ULV", 0xFF5555),
    LV("lv", "LV", 0xAAAAAA),
    MV("mv", "MV", 0xFFAA00),
    HV("hv", "HV", 0xFFFF55),
    EV("ev", "EV", 0x555555),
    IV("iv", "IV", 0x5555FF),
    LUV("luv", "LuV", 0xFF55FF),
    ZPM("zpm", "ZPM", 0x55FFFF),
    UV("uv", "UV", 0x00AA00),
    UHV("uhv", "UHV", 0x8B0000),
    UEV("uev", "UEV", 0x800080),
    UIV("uiv", "UIV", 0x020DAA),
    UMV("umv", "UMV", 0x6B4423),
    UXV("uxv", "UXV", 0x00FFFF),
    MAX("max", "MAX", 0xFFFFFF);

    /** 方块与物品 id 中使用的小写片段。 */
    private final String id;

    /** 玩家读到的缩写，例如 {@code LuV}。 */
    private final String code;

    /** 该等级固定的颜色 {@code 0xRRGGBB}；MAX 是例外，见 {@link #colour()}。 */
    private final int colour;

    GPColorTier(String id, String code, int colour) {
        this.id = id;
        this.code = code;
        this.colour = colour;
    }

    public String id() {
        return this.id;
    }

    public String code() {
        return this.code;
    }

    /**
     * 该等级的颜色 {@code 0xRRGGBB}，不含 alpha 通道。
     *
     * <p>MAX 会走遍光谱：调用方都是文本，每帧重建，所以每次再问一次正是它能动起来的原因。
     * 方块的颜色则烘进了模型网格，因此端口的环改用贴图做动画，在这里索取白色——
     * {@link #fixedColour()} 就是那个值。</p>
     *
     * <p>从时钟读取而不是逐 tick 推进，且手写而不经 {@code java.awt.Color}，后者会把 AWT
     * 拖进专用服务器只为挑一个色相。</p>
     */
    public int colour() {
        if (this == MAX) {
            return spectrum();
        }
        return this.colour;
    }

    /** 按声明返回颜色，MAX 保持平白而不是走动的光谱。 */
    public int fixedColour() {
        return this.colour;
    }

    /** 光谱走完一整圈所需的毫秒数。 */
    private static final long SPECTRUM_PERIOD_MS = 1000L;

    private static int spectrum() {
        float turn = (System.currentTimeMillis() % SPECTRUM_PERIOD_MS) / (float) SPECTRUM_PERIOD_MS;
        return hsvToRgb(turn, 1.0F, 1.0F);
    }

    /** {@code 0..1} 区间内的 {@code h, s, v} 转 {@code 0xRRGGBB}。 */
    @SuppressWarnings("SameParameterValue")
    private static int hsvToRgb(float h, float s, float v) {
        float scaled = (h - (float) Math.floor(h)) * 6.0F;
        int sector = (int) scaled;
        float fraction = scaled - sector;
        float p = v * (1.0F - s);
        float q = v * (1.0F - s * fraction);
        float t = v * (1.0F - s * (1.0F - fraction));
        float r;
        float g;
        float b;
        switch (sector % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255.0F) << 16)
                | (Math.round(g * 255.0F) << 8)
                | Math.round(b * 255.0F);
    }

    /** 从 1 开始的等级，与 {@link #id()} 及命名规则一致。 */
    public int level() {
        return ordinal() + 1;
    }

    /** 按从 1 开始的等级查表，越界时夹紧到范围内。 */
    public static GPColorTier byLevel(int level) {
        GPColorTier[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, level - 1))];
    }
}
