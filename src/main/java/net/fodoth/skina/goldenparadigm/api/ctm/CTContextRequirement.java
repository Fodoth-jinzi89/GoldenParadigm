package net.fodoth.skina.goldenparadigm.api.ctm;

/**
 * 一种布局实际要读哪几个邻居。
 *
 * <p>每读一个邻居都要查一次方块，所以用不到对角线的布局（所有 4×4 图纸）在这里声明清楚，
 * 四个角落根本不会被查询。</p>
 */
public final class CTContextRequirement {

    final boolean up;
    final boolean down;
    final boolean left;
    final boolean right;
    final boolean topLeft;
    final boolean topRight;
    final boolean bottomLeft;
    final boolean bottomRight;

    private CTContextRequirement(Builder builder) {
        this.up = builder.up;
        this.down = builder.down;
        this.left = builder.left;
        this.right = builder.right;
        this.topLeft = builder.topLeft;
        this.topRight = builder.topRight;
        this.bottomLeft = builder.bottomLeft;
        this.bottomRight = builder.bottomRight;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private boolean up;
        private boolean down;
        private boolean left;
        private boolean right;
        private boolean topLeft;
        private boolean topRight;
        private boolean bottomLeft;
        private boolean bottomRight;

        public Builder up() {
            this.up = true;
            return this;
        }

        public Builder down() {
            this.down = true;
            return this;
        }

        public Builder left() {
            this.left = true;
            return this;
        }

        public Builder right() {
            this.right = true;
            return this;
        }

        public Builder topLeft() {
            this.topLeft = true;
            return this;
        }

        public Builder topRight() {
            this.topRight = true;
            return this;
        }

        public Builder bottomLeft() {
            this.bottomLeft = true;
            return this;
        }

        public Builder bottomRight() {
            this.bottomRight = true;
            return this;
        }

        public Builder horizontal() {
            return left().right();
        }

        public Builder vertical() {
            return up().down();
        }

        public Builder axisAligned() {
            return horizontal().vertical();
        }

        public Builder corners() {
            return topLeft().topRight().bottomLeft().bottomRight();
        }

        public Builder all() {
            return axisAligned().corners();
        }

        public CTContextRequirement build() {
            return new CTContextRequirement(this);
        }
    }
}
