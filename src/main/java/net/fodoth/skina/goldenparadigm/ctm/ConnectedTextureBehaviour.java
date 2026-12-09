package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Decides, for one face, which sheet to sample and whether a neighbour continues it.
 *
 * <p>Faces are described in their own UV space. {@link #buildContext} walks the four edges and, when
 * the layout asks for them, the four diagonals, and reports them as up/down/left/right of the texture
 * rather than as world directions — so a layout formula can be written once and read on all six
 * faces.</p>
 */
public abstract class ConnectedTextureBehaviour {

    /** The sheet pairing for this face, or {@code null} to leave the quad as authored. */
    @Nullable
    public abstract CTSpriteShift shift(BlockState state, Direction direction,
                                        @Nullable TextureAtlasSprite original);

    /** The layout for this face, or {@code null} to skip the face entirely. */
    @Nullable
    public CTType dataType(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction) {
        CTSpriteShift shift = shift(state, direction, null);
        return shift == null ? null : shift.type();
    }

    /** Whether a face hidden behind a full neighbour should still be meshed for its context. */
    public boolean buildContextForOccludedDirections() {
        return false;
    }

    /**
     * Whether {@code other} continues {@code state}.
     *
     * <p>The default compares blocks. Here the interesting case is a wall continuing into a port or a
     * machine plate, which is a different block, so {@link CTCasingBehaviour} overrides this.</p>
     */
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter level,
                              BlockPos pos, BlockPos otherPos, Direction face) {
        return !isBeingBlocked(state, level, pos, otherPos, face) && state.getBlock() == other.getBlock();
    }

    /**
     * Whether a face is hidden by a full block one step diagonally, which makes a straight connection
     * read as a corner instead.
     */
    protected boolean isBeingBlocked(BlockState state, BlockAndTintGetter level, BlockPos pos,
                                     BlockPos otherPos, Direction face) {
        BlockPos blockingPos = otherPos.relative(face);
        BlockState blockingState = level.getBlockState(blockingPos);

        if (!Block.isFaceFull(blockingState.getShape(level, blockingPos), face.getOpposite())) {
            return false;
        }
        if (face.getAxis().choose(pos.getX(), pos.getY(), pos.getZ())
                != face.getAxis().choose(otherPos.getX(), otherPos.getY(), otherPos.getZ())) {
            return false;
        }

        BlockState blockState = level.getBlockState(pos);
        return connectsTo(state,
                appearanceOf(level, blockState, face.getOpposite(), pos.relative(face), blockingPos),
                level, pos, blockingPos, face);
    }

    /** The neighbour's state as seen through {@code face}, so a dyed or wrapped block can answer. */
    protected BlockState appearanceOf(BlockAndTintGetter level, BlockState reference, Direction face,
                                      BlockPos fromPos, BlockPos toPos) {
        BlockState state = level.getBlockState(toPos);
        return state.getAppearance(level, toPos, face, reference, fromPos);
    }

    /** Whether the texture is mirrored on this face, which swaps the meaning of left and right. */
    protected boolean reverseUvHorizontally(BlockState state, Direction face) {
        return false;
    }

    /** Whether the texture is flipped on this face, which swaps the meaning of up and down. */
    protected boolean reverseUvVertically(BlockState state, Direction face) {
        return false;
    }

    /** Which world direction is "up" on this face's texture. */
    protected Direction upDirection(BlockState state, Direction face) {
        return face.getAxis().isHorizontal() ? Direction.UP : Direction.NORTH;
    }

    /** Which world direction is "right" on this face's texture. */
    protected Direction rightDirection(BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.WEST;
    }

    /**
     * Walks the neighbours this layout cares about and fills in the context.
     *
     * <p>The horizontal and vertical axes are taken from the face, then negated for faces that look in
     * the negative direction — a quad seen from the west is mirrored relative to one seen from the
     * east. {@code DOWN} needs both axes flipped on top of that, so the texture still reads upright
     * when the player looks up at it.</p>
     */
    public CTContext buildContext(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face,
                                  ContextRequirement requirement) {
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        Direction horizontal = rightDirection(state, face);
        Direction vertical = upDirection(state, face);
        // Positive faces mirror the horizontal axis: a face seen from the east is not laid out the same
        // way as one seen from the west, and "right" on the texture follows the viewer, not the world.
        if (positive) {
            horizontal = horizontal.getOpposite();
        }
        if (face == Direction.DOWN) {
            vertical = vertical.getOpposite();
            horizontal = horizontal.getOpposite();
        }

        final Direction h = horizontal;
        final Direction v = vertical;
        int sh = reverseUvHorizontally(state, face) ? -1 : 1;
        int sv = reverseUvVertically(state, face) ? -1 : 1;

        CTContext context = new CTContext();
        if (requirement.up) {
            context.up = test(level, pos, state, face, h, v, 0, sv);
        }
        if (requirement.down) {
            context.down = test(level, pos, state, face, h, v, 0, -sv);
        }
        if (requirement.left) {
            context.left = test(level, pos, state, face, h, v, -sh, 0);
        }
        if (requirement.right) {
            context.right = test(level, pos, state, face, h, v, sh, 0);
        }
        // A corner only counts when both of its edges do: a diagonal neighbour with no shared edge is
        // not something a sheet can draw.
        if (requirement.topLeft) {
            context.topLeft = context.up && context.left && test(level, pos, state, face, h, v, -sh, sv);
        }
        if (requirement.topRight) {
            context.topRight = context.up && context.right && test(level, pos, state, face, h, v, sh, sv);
        }
        if (requirement.bottomLeft) {
            context.bottomLeft = context.down && context.left && test(level, pos, state, face, h, v, -sh, -sv);
        }
        if (requirement.bottomRight) {
            context.bottomRight = context.down && context.right && test(level, pos, state, face, h, v, sh, -sv);
        }
        return context;
    }

    private boolean test(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face,
                         Direction horizontal, Direction vertical, int sh, int sv) {
        BlockPos targetPos = pos.relative(horizontal, sh).relative(vertical, sv);
        BlockState reference = level.getBlockState(pos);
        BlockState target = appearanceOf(level, reference, face, pos, targetPos);
        return connectsTo(state, target, level, pos, targetPos, face);
    }
}
