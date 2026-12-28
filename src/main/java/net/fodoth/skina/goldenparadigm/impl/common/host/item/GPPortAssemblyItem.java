package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.minecraft.world.level.block.Block;

/**
 * 仓室组装机的物品：名称与结构清单按它自己的 3×7×3 形状描述。
 */
public class GPPortAssemblyItem extends AbstractGPHostItem {

    private static final String KIND = "tooltip.goldenparadigm.port_assembly.kind.value";

    public GPPortAssemblyItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    @SuppressWarnings("RedundantMethodOverride")
    protected int sizeX() {
        return 3;
    }

    @Override
    protected int sizeY() {
        return 7;
    }

    @Override
    @SuppressWarnings("RedundantMethodOverride")
    protected int sizeZ() {
        return 3;
    }

    @Override
    protected int coilCount() {
        return 0;
    }

    @Override
    protected String kindKey() {
        return KIND;
    }
}
