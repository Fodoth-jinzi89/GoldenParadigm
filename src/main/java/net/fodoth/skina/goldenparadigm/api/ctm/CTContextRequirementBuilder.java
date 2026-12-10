package net.fodoth.skina.goldenparadigm.api.ctm;

/**
 * {@link CTContextRequirement} 的建造器。
 *
 * <p>原先写作 {@code CTContextRequirementBuilder} 嵌套类，扁平化后独立成文件；用法不变：
 * {@code CTContextRequirement.builder().all().build()}。</p>
 *
 * <p>字段与 {@link CTContextRequirement} 的构造函数都已是同包可见：拆成两个顶层类之后，
 * 嵌套类之间那份私有成员的访问权没有了，而构造仍然只由本建造器发起。</p>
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
