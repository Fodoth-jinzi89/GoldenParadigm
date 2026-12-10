package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 端口方块的实现：提供方块实体与 codec 重建所需的具体工厂，
 * 以及抽象方块刻意留在 api 之外、属于注册表的那几件事——机壳表与方块实体类型。
 */
public class GPPortBlock extends AbstractGPPortBlock {

    static {
        // 能力注册按方块实体类型进行，而类型在注册表里：api 只留了一个来源，在这里接上。
        // 放在静态块里，因为端口方块在方块注册阶段就被创建，早于 RegisterCapabilitiesEvent。
        GPPortCapabilities.installPortType(() -> GPBlockEntities.PORT.get());
    }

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

    /** 等级机壳在机壳表里的位置，紧跟在三种通用机壳之后。 */
    @Override
    protected int tierShellIndex(GPPortTier tier) {
        return GPBlocks.tierShellIndex(tier.colours());
    }

    /** 下标对应的机壳方块，越界时夹到两端。 */
    @Override
    protected Block casingAt(int index) {
        return GPBlocks.casingAt(index);
    }

    /** 只有本模组的端口方块实体才需要 tick。 */
    @Override
    protected boolean isPortBlockEntityType(BlockEntityType<?> type) {
        return type == GPBlockEntities.PORT.get();
    }
}
