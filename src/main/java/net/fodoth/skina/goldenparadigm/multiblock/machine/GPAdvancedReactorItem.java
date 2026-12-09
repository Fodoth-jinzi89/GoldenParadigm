package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.multiblock.item.GPMachineItem;
import net.minecraft.world.level.block.Block;

/**
 * 进阶反应釜的物品：并行控件是 4× 版本，形状里没有线圈。
 */
public class GPAdvancedReactorItem extends GPMachineItem {

    private static final String CIRCUIT_PARALLEL_4X =
            "tooltip.goldenparadigm.chemical_reactor.circuit.parallel_4x";

    public GPAdvancedReactorItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    protected String parallelCircuitKey() {
        return CIRCUIT_PARALLEL_4X;
    }

    /** 本机形状没有线圈。 */
    @Override
    protected int coilCount() {
        return 0;
    }
}
