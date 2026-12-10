package net.fodoth.skina.goldenparadigm.api.ctm;

/**
 * {@link CTContextRequirement} 的建造器。
 *
 * <p>用法：{@code CTContextRequirement.builder().all().build()}。</p>
 *
 * <p>字段与 {@link CTContextRequirement} 的构造器都是同包可见：两者分处两个顶层类，
 * 构造仍然只由本建造器发起。</p>
 */
public class CTContextRequirementBuilder {

    boolean up;
    boolean down;
    boolean left;
    boolean right;
    boolean topLeft;
    boolean topRight;
    boolean bottomLeft;
    boolean bottomRight;

    public CTContextRequirementBuilder up() {
        this.up = true;
        return this;
    }

    public CTContextRequirementBuilder down() {
        this.down = true;
        return this;
    }

    public CTContextRequirementBuilder left() {
        this.left = true;
        return this;
    }

    public CTContextRequirementBuilder right() {
        this.right = true;
        return this;
    }

    public CTContextRequirementBuilder topLeft() {
        this.topLeft = true;
        return this;
    }

    public CTContextRequirementBuilder topRight() {
        this.topRight = true;
        return this;
    }

    public CTContextRequirementBuilder bottomLeft() {
        this.bottomLeft = true;
        return this;
    }

    public CTContextRequirementBuilder bottomRight() {
        this.bottomRight = true;
        return this;
    }

    public CTContextRequirementBuilder horizontal() {
        return left().right();
    }

    public CTContextRequirementBuilder vertical() {
        return up().down();
    }

    public CTContextRequirementBuilder axisAligned() {
        return horizontal().vertical();
    }

    public CTContextRequirementBuilder corners() {
        return topLeft().topRight().bottomLeft().bottomRight();
    }

    public CTContextRequirementBuilder all() {
        return axisAligned().corners();
    }

    public CTContextRequirement build() {
        return new CTContextRequirement(this);
    }
}
