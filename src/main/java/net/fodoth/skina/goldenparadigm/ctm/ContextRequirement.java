package net.fodoth.skina.goldenparadigm.ctm;

/**
 * Which of the eight neighbours a layout actually reads.
 *
 * <p>Reading a neighbour costs a block lookup, so a layout that has no use for the diagonals — every
 * 4x4 sheet — declares that here and the corners are never tested at all.</p>
 */
public final class ContextRequirement {

    final boolean up;
    final boolean down;
    final boolean left;
    final boolean right;
    final boolean topLeft;
    final boolean topRight;
    final boolean bottomLeft;
    final boolean bottomRight;

    private ContextRequirement(Builder builder) {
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

        public ContextRequirement build() {
            return new ContextRequirement(this);
        }
    }
}
