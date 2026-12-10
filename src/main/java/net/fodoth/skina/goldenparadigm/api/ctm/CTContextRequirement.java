package net.fodoth.skina.goldenparadigm.api.ctm;

/**
 * 一种布局实际要读哪几个邻居。
 *
 * <p>每读一个邻居都要查一次方块，所以用不到对角线的布局（所有 4×4 图纸）在这里声明清楚，
 * 四个角落根本不会被查询。</p>
 */
public class CTContextRequirement {

    private final boolean up;
    private final boolean down;
    private final boolean left;
    private final boolean right;
    private final boolean topLeft;
    private final boolean topRight;
    private final boolean bottomLeft;
    private final boolean bottomRight;

    CTContextRequirement(CTContextRequirementBuilder builder) {
        this.up = builder.up;
        this.down = builder.down;
        this.left = builder.left;
        this.right = builder.right;
        this.topLeft = builder.topLeft;
        this.topRight = builder.topRight;
        this.bottomLeft = builder.bottomLeft;
        this.bottomRight = builder.bottomRight;
    }

    public boolean up() {
        return this.up;
    }

    public boolean down() {
        return this.down;
    }

    public boolean left() {
        return this.left;
    }

    public boolean right() {
        return this.right;
    }

    public boolean topLeft() {
        return this.topLeft;
    }

    public boolean topRight() {
        return this.topRight;
    }

    public boolean bottomLeft() {
        return this.bottomLeft;
    }

    public boolean bottomRight() {
        return this.bottomRight;
    }

    public static CTContextRequirementBuilder builder() {
        return new CTContextRequirementBuilder();
    }
}
