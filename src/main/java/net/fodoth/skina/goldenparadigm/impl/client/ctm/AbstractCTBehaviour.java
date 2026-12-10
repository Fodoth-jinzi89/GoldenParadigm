package net.fodoth.skina.goldenparadigm.impl.client.ctm;

import net.fodoth.skina.goldenparadigm.api.ctm.CTContext;
import net.fodoth.skina.goldenparadigm.api.ctm.CTContextRequirement;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 决定某个面该采样哪张图纸，以及某个邻居算不算与它连通。
 *
 * <p>面的描述发生在它自己的 UV 空间里。{@link #buildContext} 会走一遍四条边、以及布局要求时的
 * 四条对角线，报告的是贴图上的上／下／左／右，而不是世界方向——这样一条布局公式只需要写一次，
 * 六个面都能用。</p>
 */
public abstract class AbstractCTBehaviour {

    /** 这个面该用的图纸配对；返回 {@code null} 表示保持模型原样。 */
    @Nullable
    public abstract CTSpriteShift shift(BlockState state, Direction direction,
                                        @Nullable TextureAtlasSprite original);

    /** 这个面使用的布局；返回 {@code null} 表示整个面跳过。 */
    @Nullable
    public ICTType dataType(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction) {
        CTSpriteShift shift = shift(state, direction, null);
        return shift == null ? null : shift.type();
    }

    /** 被实心邻居完全挡住的面，是否仍然为了上下文而参与构建。 */
    public boolean buildContextForOccludedDirections() {
        return false;
    }

    /**
     * {@code other} 是否延续 {@code state}。
     *
     * <p>默认实现比较方块本身。这里真正关心的是「墙延伸进端口或机器底板」——那是另一种方块，
     * 所以由 {@link CTCasingBehaviour} 覆写。</p>
     */
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter level,
                              BlockPos pos, BlockPos otherPos, Direction face) {
        return !isBeingBlocked(state, level, pos, otherPos, face) && state.getBlock() == other.getBlock();
    }

    /**
     * 这个面是否被斜向一步的实心方块挡住——挡住时，直线连通应当读作转角。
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

    /** 隔着 {@code face} 看到的邻居状态，让染色或包装过的方块有机会自己作答。 */
    protected BlockState appearanceOf(BlockAndTintGetter level, BlockState reference, Direction face,
                                      BlockPos fromPos, BlockPos toPos) {
        BlockState state = level.getBlockState(toPos);
        return state.getAppearance(level, toPos, face, reference, fromPos);
    }

    /** 这个面的贴图是否水平镜像——镜像会调换左右的含义。 */
    protected boolean reverseUvHorizontally(BlockState state, Direction face) {
        return false;
    }

    /** 这个面的贴图是否上下翻转——翻转会调换上下的含义。 */
    protected boolean reverseUvVertically(BlockState state, Direction face) {
        return false;
    }

    /** 这个面的贴图上，「上」对应哪个世界方向。 */
    protected Direction upDirection(BlockState state, Direction face) {
        return face.getAxis().isHorizontal() ? Direction.UP : Direction.NORTH;
    }

    /** 这个面的贴图上，「右」对应哪个世界方向。 */
    protected Direction rightDirection(BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.WEST;
    }

    /**
     * 走一遍这个布局关心的邻居，填好上下文。
     *
     * <p>水平与竖直两条轴先取自面本身，再对正方向的面做翻转——从东边看过去的面，与从西边看过去的
     * 面，排布是镜像的。{@code DOWN} 还要在此外把两条轴都翻一次，玩家抬头看时贴图才是正的。</p>
     */
    public CTContext buildContext(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction face,
                                  CTContextRequirement requirement) {
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        Direction horizontal = rightDirection(state, face);
        Direction vertical = upDirection(state, face);
        // 正方向的面要镜像水平轴：从东边看的面与从西边看的面排布不同，「右」跟着观察者走，
        // 而不是跟着世界坐标走。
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
        if (requirement.up()) {
            context.up = test(level, pos, state, face, h, v, 0, sv);
        }
        if (requirement.down()) {
            context.down = test(level, pos, state, face, h, v, 0, -sv);
        }
        if (requirement.left()) {
            context.left = test(level, pos, state, face, h, v, -sh, 0);
        }
        if (requirement.right()) {
            context.right = test(level, pos, state, face, h, v, sh, 0);
        }
        // 转角只有在两条相邻边都连通时才算：只有一个斜向邻居、两边都不挨着，是图纸画不出来的情况。
        if (requirement.topLeft()) {
            context.topLeft = context.up && context.left && test(level, pos, state, face, h, v, -sh, sv);
        }
        if (requirement.topRight()) {
            context.topRight = context.up && context.right && test(level, pos, state, face, h, v, sh, sv);
        }
        if (requirement.bottomLeft()) {
            context.bottomLeft = context.down && context.left && test(level, pos, state, face, h, v, -sh, -sv);
        }
        if (requirement.bottomRight()) {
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
