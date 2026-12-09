package net.fodoth.skina.goldenparadigm.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * The available layouts, with the same cell packing Create's connected textures use.
 *
 * <p>The packing is kept identical on purpose: existing {@code _ctm} art in this modpack was drawn
 * against those tables, so a casing's sheet can move from Create's renderer to this one and look the
 * same. Changing a formula here silently redraws every sheet that uses the layout, which is why each
 * one is a straight port rather than a tidier rewrite.</p>
 */
public enum CTTypes implements CTType {

    HORIZONTAL(2, ContextRequirement.builder().horizontal().build()) {
        @Override
        public int textureIndex(CTContext c) {
            return (c.right ? 1 : 0) + (c.left ? 2 : 0);
        }
    },

    VERTICAL(2, ContextRequirement.builder().vertical().build()) {
        @Override
        public int textureIndex(CTContext c) {
            return (c.up ? 1 : 0) + (c.down ? 2 : 0);
        }
    },

    /**
     * Eight directions, packed into an 8x8 sheet.
     *
     * <p>The four edge bits address a 4x4 block of cells, the four corner bits then subdivide it: with
     * no missing edge they walk the packed index space, with one missing edge they select one of three
     * corner variants along the sheet's edge rows. The result is 47 reachable cells, and the arithmetic
     * below is the only description of where each one lives.</p>
     */
    OMNIDIRECTIONAL(8, ContextRequirement.builder().all().build()) {
        @Override
        public int textureIndex(CTContext c) {
            int tileX = 0;
            int tileY = 0;
            int borders = (!c.up ? 1 : 0) + (!c.down ? 1 : 0)
                    + (!c.left ? 1 : 0) + (!c.right ? 1 : 0);

            if (c.up) {
                tileX++;
            }
            if (c.down) {
                tileX += 2;
            }
            if (c.left) {
                tileY++;
            }
            if (c.right) {
                tileY += 2;
            }

            if (borders == 0) {
                if (c.topRight) {
                    tileX++;
                }
                if (c.topLeft) {
                    tileX += 2;
                }
                if (c.bottomRight) {
                    tileY += 2;
                }
                if (c.bottomLeft) {
                    tileY++;
                }
            }

            if (borders == 1) {
                if (!c.right && (c.topLeft || c.bottomLeft)) {
                    tileY = 4;
                    tileX = -1 + (c.bottomLeft ? 1 : 0) + (c.topLeft ? 1 : 0) * 2;
                }
                if (!c.left && (c.topRight || c.bottomRight)) {
                    tileY = 5;
                    tileX = -1 + (c.bottomRight ? 1 : 0) + (c.topRight ? 1 : 0) * 2;
                }
                if (!c.down && (c.topLeft || c.topRight)) {
                    tileY = 6;
                    tileX = -1 + (c.topLeft ? 1 : 0) + (c.topRight ? 1 : 0) * 2;
                }
                if (!c.up && (c.bottomLeft || c.bottomRight)) {
                    tileY = 7;
                    tileX = -1 + (c.bottomLeft ? 1 : 0) + (c.bottomRight ? 1 : 0) * 2;
                }
            }

            if (borders == 2
                    && ((c.up && c.left && c.topLeft) || (c.down && c.left && c.bottomLeft)
                    || (c.up && c.right && c.topRight) || (c.down && c.right && c.bottomRight))) {
                tileX += 3;
            }

            return tileX + 8 * tileY;
        }
    },

    ROOF(4, ContextRequirement.builder().all().build()) {
        @Override
        public int textureIndex(CTContext c) {
            boolean upDrops = c.down && !c.up && (c.left || c.right);
            boolean downDrops = !c.down && c.up && (c.left || c.right);
            boolean leftDrops = !c.left && c.right && (c.up || c.down);
            boolean rightDrops = c.left && !c.right && (c.up || c.down);

            if (upDrops) {
                if (leftDrops) {
                    return c.bottomRight ? 0 : 5;
                }
                if (rightDrops) {
                    return c.bottomLeft ? 2 : 5;
                }
                return 1;
            }

            if (downDrops) {
                if (leftDrops) {
                    return c.topRight ? 8 : 5;
                }
                if (rightDrops) {
                    return c.topLeft ? 10 : 5;
                }
                return 9;
            }

            if (leftDrops) {
                return 4;
            }
            if (rightDrops) {
                return 6;
            }

            if (!c.up || !c.down || !c.left) {
                return 5;
            }

            if (c.bottomLeft && c.topRight) {
                if (c.topLeft && !c.bottomRight) {
                    return 12;
                }
                if (c.bottomRight && !c.topLeft) {
                    return 15;
                }
                if (!c.bottomRight) {
                    return 7;
                }
            }

            if (c.bottomRight && c.topLeft) {
                if (c.topRight && !c.bottomLeft) {
                    return 13;
                }
                if (c.bottomLeft && !c.topRight) {
                    return 14;
                }
                if (!c.bottomLeft) {
                    return 11;
                }
            }

            return 5;
        }
    },

    ROOF_STAIR(4, ContextRequirement.builder().axisAligned().build()) {
        private final int[][] mapping = {
                {1, 6, 9, 4},
                {14, 12, 13, 15},
                {2, 10, 8, 0},
                {5, 5, 5, 5}
        };

        @Override
        public int textureIndex(CTContext c) {
            int type = (c.up ? 2 : 0) + (c.right ? 1 : 0);
            int rot = (c.left ? 2 : 0) + (c.down ? 1 : 0);
            return mapping[type][rot];
        }
    },

    CROSS(4, ContextRequirement.builder().axisAligned().build()) {
        @Override
        public int textureIndex(CTContext c) {
            return (c.up ? 1 : 0) + (c.down ? 2 : 0) + (c.left ? 4 : 0) + (c.right ? 8 : 0);
        }
    },

    RECTANGLE(4, ContextRequirement.builder().axisAligned().build()) {
        @Override
        public int textureIndex(CTContext c) {
            int x = c.left && c.right ? 2 : c.left ? 3 : c.right ? 1 : 0;
            int y = c.up && c.down ? 1 : c.up ? 2 : c.down ? 0 : 3;
            return x + y * 4;
        }
    };

    private final ResourceLocation id;
    private final int sheetSize;
    private final ContextRequirement requirement;

    CTTypes(int sheetSize, ContextRequirement requirement) {
        this.id = ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                name().toLowerCase(Locale.ROOT));
        this.sheetSize = sheetSize;
        this.requirement = requirement;
    }

    @Override
    public ResourceLocation id() {
        return id;
    }

    @Override
    public int sheetSize() {
        return sheetSize;
    }

    @Override
    public ContextRequirement requirement() {
        return requirement;
    }
}
