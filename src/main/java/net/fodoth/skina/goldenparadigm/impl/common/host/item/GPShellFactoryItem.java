package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.minecraft.world.level.block.Block;

/**
 * 机壳加工厂的物品：名称与结构清单按它自己的 5×3×4 形状描述。
 */
public class GPShellFactoryItem extends AbstractGPHostItem {

    private static final String KIND = "tooltip.goldenparadigm.shell_factory.kind.value";

    public GPShellFactoryItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    protected int sizeX() {
        return 5;
    }

    @Override
    protected int sizeY() {
        return 3;
    }

    @Override
    protected int sizeZ() {
        return 4;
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
