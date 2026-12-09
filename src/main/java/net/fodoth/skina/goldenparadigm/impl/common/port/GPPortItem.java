package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortItem;
import net.minecraft.world.item.Item;

/** 端口物品的实现：只把方块上的种类/方向/等级交给抽象类。 */
public class GPPortItem extends AbstractGPPortItem {

    public GPPortItem(AbstractGPPortBlock block, Item.Properties properties) {
        super(block, properties);
    }
}
