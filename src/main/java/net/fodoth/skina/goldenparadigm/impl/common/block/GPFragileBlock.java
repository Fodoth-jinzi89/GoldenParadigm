package net.fodoth.skina.goldenparadigm.impl.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

/**
 * 易碎浮空/垫脚方块：放置后计划 200 刻自动消失，不产生掉落物。
 */
public class GPFragileBlock extends Block {

    public static final int LIFETIME_TICKS = 200;

    public GPFragileBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(@NotNull BlockState state, Level level, @NotNull BlockPos pos, @NotNull BlockState oldState,
                           boolean movedByPiston) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, LIFETIME_TICKS);
        }
    }

    @Override
    protected void tick(BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull RandomSource random) {
        if (state.is(this)) {
            level.removeBlock(pos, false);
        }
    }
}
