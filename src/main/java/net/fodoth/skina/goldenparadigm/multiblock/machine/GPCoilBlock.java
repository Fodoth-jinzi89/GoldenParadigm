package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock;
import org.jetbrains.annotations.NotNull;

/** 铜线圈：结构中的状态方块，机器运行时点亮。 */
public class GPCoilBlock extends Block {

    public static final BooleanProperty LIT = BooleanProperty.create("lit");

    public GPCoilBlock(Properties properties) {
        super(properties);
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
}
