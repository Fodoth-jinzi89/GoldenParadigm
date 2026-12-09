package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** 端口方块的实现：只提供方块实体与 codec 重建所需的具体工厂。 */
public class GPPortBlock extends AbstractGPPortBlock {

    public GPPortBlock(Properties properties, GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        super(properties, kind, mode, tier);
    }

    @Override
    protected AbstractGPPortBlock createPort(Properties properties, GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        return new GPPortBlock(properties, kind, mode, tier);
    }

    @Override
    protected AbstractGPPortBE createBlockEntity(BlockPos pos, BlockState state) {
        return new GPPortBlockEntity(pos, state);
    }
}
