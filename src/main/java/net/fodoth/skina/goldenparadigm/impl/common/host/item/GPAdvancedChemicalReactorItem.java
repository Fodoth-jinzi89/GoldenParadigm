package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostItemShape;

import net.minecraft.world.level.block.Block;

/**
 * 进阶反应釜的物品：并行控件是 4× 版本，形状按新的两级结构描述。
 */
public class GPAdvancedChemicalReactorItem extends AbstractGPHostItem {

    private static final String CIRCUIT_PARALLEL_4X =
            "tooltip.goldenparadigm.chemical_reactor.circuit.parallel_4x";

    private static final int COILS = 6;
    private static final int TIER_ONE_EXTRA = 24;
    private static final int TIER_TWO_EXTRA = 512;

    public GPAdvancedChemicalReactorItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    public int tierCount() {
        return 2;
    }

    @Override
    protected GPHostItemShape shapeOf(int tier) {
        GPHostItemShape base = super.shapeOf(tier);
        if (tier < 2) {
            return new GPHostItemShape(1, 7, 5, 5, 3, COILS, MIN_SHELLS,
                    TIER_ONE_EXTRA, base.parts());
        }
        return new GPHostItemShape(2, 13, 11, 10, 4, COILS, MIN_SHELLS,
                TIER_TWO_EXTRA, base.parts());
    }

    @Override
    protected String parallelCircuitKey() {
        return CIRCUIT_PARALLEL_4X;
    }
}
