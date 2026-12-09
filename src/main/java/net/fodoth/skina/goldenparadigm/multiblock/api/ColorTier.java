package net.fodoth.skina.goldenparadigm.multiblock.api;

/**
 * The voltage ladder and the colour each rung is drawn in.
 *
 * <p>Holds only what a colour needs — the id fragment, the code the player reads, and the colour —
 * so it can be used by anything that wants to label a tier without dragging in 原实现。 {@code PortTier}
 * adds the port behaviour on top of these same rungs and delegates its colour here; the casing items
 * use this enum directly.</p>
 *
 * <p>The colour is plain {@code 0xRRGGBB} rather than {@code ChatFormatting}, which only has the
 * sixteen legacy colours — there is no brown there, and UMV is brown. Owning the number in one place
 * is what keeps the port's ring, its name and the casing's tooltip from drifting apart.</p>
 */
public enum ColorTier {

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

    /** Lower-case fragment used in block and item ids. */
    private final String id;

    /** Shorthand the player reads, e.g. {@code LuV}. */
    private final String code;

    /** The tier's fixed colour as {@code 0xRRGGBB}; MAX is the exception, see {@link #colour()}. */
    private final int colour;

    ColorTier(String id, String code, int colour) {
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
     * The tier's colour as {@code 0xRRGGBB}, without an alpha channel.
     *
     * <p>MAX walks the spectrum: the callers are text, which is rebuilt every frame, so asking again
     * each time is what makes it animate. A block's colour is baked into its mesh instead, which is
     * why the port's ring animates through a texture and asks for white here — {@link #fixedColour()}
     * is that figure.</p>
     *
     * <p>Read from the clock rather than ticked, and written by hand rather than through
     * {@code java.awt.Color}, which would drag AWT into a dedicated server to pick a hue.</p>
     */
    public int colour() {
        if (this == MAX) {
            return spectrum();
        }
        return this.colour;
    }

    /** The colour as declared, with MAX left at its flat white rather than the running spectrum. */
    public int fixedColour() {
        return this.colour;
    }

    /** One full cycle of the spectrum, in milliseconds. */
    private static final long SPECTRUM_PERIOD_MS = 1000L;

    private static int spectrum() {
        float turn = (System.currentTimeMillis() % SPECTRUM_PERIOD_MS) / (float) SPECTRUM_PERIOD_MS;
        return hsvToRgb(turn, 1.0F, 1.0F);
    }

    /** {@code h, s, v} in {@code 0..1} to {@code 0xRRGGBB}. */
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

    /** One-based level, matching {@link #id()} and the naming scheme. */
    public int level() {
        return ordinal() + 1;
    }

    /** Looks a tier up by its one-based level, clamped into range. */
    public static ColorTier byLevel(int level) {
        ColorTier[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, level - 1))];
    }
}
