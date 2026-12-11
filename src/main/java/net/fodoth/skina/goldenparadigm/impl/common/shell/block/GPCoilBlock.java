package net.fodoth.skina.goldenparadigm.impl.common.shell.block;

import net.fodoth.skina.goldenparadigm.api.ctm.CTTypes;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.NotNull;

/**
 * 铜线圈：结构中的状态方块，机器运行时点亮。
 *
 * <p>点亮前后是两张不同的连接底板，而连接纹理按方块 id 解析，所以这里不能把 lit 直接做成
 * 同一个方块的两张 {@code _ctm}。两个不可放置的机壳（{@code coil_copper_unlit} /
 * {@code coil_copper_lit}）各自持有自己的图纸，本方块只按状态返回对应的那一个。</p>
 */
public class GPCoilBlock extends Block implements ICTConnectedBlock {

    public static final BooleanProperty LIT = BooleanProperty.create("lit");

    /** 点亮时的亮度；关闭时由方块属性回落到 0。 */
    public static final int LIT_LIGHT = 14;

    private final CTTypes layout;
    private final Block unlitCasing;
    private final Block litCasing;

    public GPCoilBlock(Properties properties, CTTypes layout,
                       Block unlitCasing, Block litCasing) {
        super(properties);
        this.layout = layout;
        this.unlitCasing = unlitCasing;
        this.litCasing = litCasing;
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context) {
        return defaultBlockState();
    }

    /** 当前状态该采哪一张连接底板。 */
    @Override
    public Block casing(BlockState state) {
        return state.getValue(LIT) ? this.litCasing : this.unlitCasing;
    }

    @Override
    public CTTypes layout() {
        return this.layout;
    }
}
