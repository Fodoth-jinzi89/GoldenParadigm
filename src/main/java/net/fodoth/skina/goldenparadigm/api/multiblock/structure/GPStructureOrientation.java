package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;

/**
 * 把化学釜的方块状态（{@code facing} + {@code roll}）映射到结构匹配器使用的坐标系。
 *
 * <p>方块状态存的是正面朝向加上绕该面的四分之一转，合起来给出二十四种物理朝向。结构匹配器改用
 * {@code forwards} 与 {@code up} 两个方向表示，两者等价，都是那二十四种，因此可以互换。</p>
 *
 * <p><b>两者的关系。</b>结构匹配器把结构展开为 {@code master + right*w - up*h + forwards*d}，
 * 其中 {@code right = forwards x up}（镜像时取反）。结构文件按最底层在前书写，行从北到南、
 * 列从西到东，所以第一行贴着正面，后面的行伸进机器内部。于是结构的列沿 {@code right}，层沿
 * {@code up}，行沿 {@code -forwards}，因此 {@code forwards} 就是朝向本身。</p>
 *
 * <p><b>为什么 {@link #baseUp} 不是简单的 {@link Direction#UP}。</b>正面朝上或朝下的机器，
 * 其正面上的“上”是水平的。方块状态变体都带 {@code uvlock: true}，它会把 {@code x} 旋转后的
 * 贴图在面上再转 180°，因此 {@code facing=up}（{@code x: 270}）时正面的上边缘指向北，
 * {@code facing=down}（{@code x: 90}）时指向南。这里按实际渲染结果取值，与模型保持一致。</p>
 *
 * <p><b>roll 的方向。</b>{@code uvlock} 会把带 {@code y}/{@code x} 旋转的变体上的 roll 转向
 * 反过来：朝向为东、南、西以及上、下时，{@code roll} 每加一，正面的上方向沿
 * {@code cross(facing, up)} 转四分之一圈。但 {@code facing=north} 的变体没有旋转也没有
 * {@code uvlock}，模型正面直接按顺时针转 roll，方向与此相反；不区分这一条会在机器侧躺
 * （roll 为奇数）时把结构沿侧向镜像。</p>
 */
public final class GPStructureOrientation {

    /** 机器绕自身朝向轴能做的四分之一转数量。 */
    public static final int QUARTER_TURNS = 4;

    private GPStructureOrientation() {
    }

    /** 给定朝向下，滚动之前正面的上方向。 */
    public static Direction baseUp(Direction facing) {
        return switch (facing) {
            case UP -> Direction.NORTH;
            case DOWN -> Direction.SOUTH;
            default -> Direction.UP;
        };
    }

    /**
     * 绕 {@code facing} 滚动 {@code roll} 个四分之一转之后，正面的上方向。
     */
    public static Direction up(Direction facing, int roll) {
        Direction up = baseUp(facing);
        // 北向变体没有 uvlock，roll 的转向与带旋转的变体相反（见类注释）。
        int turns = Math.floorMod(facing == Direction.NORTH ? -roll : roll, QUARTER_TURNS);
        for (int turn = 0; turn < turns; turn++) {
            up = cross(facing, up);
        }
        return up;
    }

    /** 在给定朝向上产生 {@code up} 的那个四分之一转，不合法时返回零。 */
    public static int roll(Direction facing, Direction up) {
        for (int roll = 0; roll < QUARTER_TURNS; roll++) {
            if (up(facing, roll) == up) {
                return roll;
            }
        }
        return 0;
    }

    /** {@code up} 是否是 {@code facing} 的正面合法上方向。 */
    @SuppressWarnings("unused")
    public static boolean isValidUp(Direction facing, Direction up) {
        return up.getAxis() != facing.getAxis();
    }

    /** 两个轴向方向的单位向量叉积；等于一次正向四分之一转。 */
    public static Direction cross(Direction a, Direction b) {
        Vec3i product = new Vec3i(a.getStepX(), a.getStepY(), a.getStepZ())
                .cross(new Vec3i(b.getStepX(), b.getStepY(), b.getStepZ()));
        Direction result = Direction.fromDelta(product.getX(), product.getY(), product.getZ());
        return result != null ? result : a;
    }

    /** 正面的右侧：{@code forwards x up}。 */
    public static Direction right(Direction facing, Direction up) {
        return cross(facing, up);
    }

    /**
     * 朝给定方向的主机所使用的结构 {@code forwards} 轴。
     *
     * <p>两者是相反的，这从命名上看不出来：匹配器的 {@code forwards} 由结构<em>指向</em>
     * 观察者，而方块状态里 {@code facing} 指向机器看的那个方向。把二者当成同一个，整个形状
     * 会跑到主机背后——面朝玩家放置的主机只有转过去才能成型。在这里翻转，建造器、匹配器与投影
     * 才共用一套约定。</p>
     */
    public static Direction patternForwards(Direction facing) {
        return facing.getOpposite();
    }

    /**
     * 布局中某一格的世界坐标。
     *
     * <p>匹配器以 {@code anchor + right*w - up*h + forwards*d} 寻址，{@code h} 自顶部向下计数，
     * {@code d} 自正面往里计数。布局自底向上存层、行从北到南，且第一行离正面最远，
     * 因此两个下标都要翻转。</p>
     *
     * <p>刻意共用：建造器、结构匹配器与投影都要摆格子，三者之间一旦漂移，投影或建好的外壳就会悄悄
     * 跑到匹配器不去看的地方。</p>
     */
    public static BlockPos cell(BlockPos anchor, Direction forwards, Direction up, boolean mirrored,
                                int height, int depth, int column, int layer, int row) {
        Direction right = right(forwards, up);
        if (mirrored) {
            right = right.getOpposite();
        }
        int downFromTop = height - 1 - layer;
        int awayFromFront = depth - 1 - row;
        return anchor
                .relative(right, column)
                .relative(up, -downFromTop)
                .relative(forwards, awayFromFront);
    }

    /**
     * 把主机位置换算到结构的锚点。
     *
     * <p>匹配器是按 {@code frontTopLeft} 写的，而不是按主机格：
     * {@code matches} 以 {@code frontTopLeft + right*w - up*h + forwards*d} 遍历每个结构格，
     * 其内部搜索会先把主机位置换算成这个锚点。直接传主机位置会让整个结构移位主机自身的偏移，
     * 于是没有一个格子对得上，永远匹配不成。</p>
     *
     * @param masterPos 主机自身的位置
     * @param masterX   主机在结构中的列
     * @param masterY   主机在结构中的高度
     * @param masterZ   主机在结构中的深度
     */
    public static BlockPos frontTopLeft(BlockPos masterPos, Direction forwards, Direction up,
                                        boolean mirrored, int masterX, int masterY, int masterZ) {
        Direction right = right(forwards, up);
        if (mirrored) {
            right = right.getOpposite();
        }
        // 锚点 = master - right*masterX + up*masterY - forwards*masterZ，
        // 也就是 translateAndRotate(masterPos, forwards, up, mirrored, -masterX, -masterY, -masterZ)。
        return masterPos
                .relative(right, -masterX)
                .relative(up, masterY)
                .relative(forwards, -masterZ);
    }
}
