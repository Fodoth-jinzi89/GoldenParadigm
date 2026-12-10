package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostItemShape;

import net.minecraft.world.level.block.Block;

/**
 * 基础反应釜的物品。
 *
 * <p>它是唯一渲染两种形状的机器：等级二在同一套机器外面包一圈铜装饰外壳。
 * 破拆清单按当前显示的等级给出，两个等级只在尺寸和附加方块数上不同，
 * 所以这边只覆写这两个数，其余从基类继承。</p>
 */
public class GPBasicChemicalReactorItem extends AbstractGPHostItem {

    /** 等级二额外包上的装饰方块数，按实际图纸数出来的总数。 */
    private static final int TIER_TWO_EXTRA_BLOCKS = 204;

    public GPBasicChemicalReactorItem(Block block, Properties properties) {
        super(block, properties, "block.goldenparadigm.shell_pe");
    }

    @Override
    public int tierCount() {
        return 2;
    }

    @Override
    protected GPHostItemShape shapeOf(int tier) {
        GPHostItemShape base = super.shapeOf(tier);
        if (tier < 2) {
            return base;
        }
        // 等级二尺寸变成 9×9×7，附加方块从 0 变成 204；主机、线圈与端口行保持不变。
        return new GPHostItemShape(2, 9, 9, 7, base.controller(), base.coils(), base.shells(),
                TIER_TWO_EXTRA_BLOCKS, base.parts());
    }
}
