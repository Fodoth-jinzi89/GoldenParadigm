package net.fodoth.skina.goldenparadigm.impl.common.projector;

import net.fodoth.skina.goldenparadigm.api.multiblock.projector.GPProjectionClient;
import net.fodoth.skina.goldenparadigm.event.GPCommonEvents;
import net.minecraft.world.item.Item;

/**
 * 投影仪物品。
 *
 * <p>行为全部由事件处理器接管，物品本身只是一个可拿在手里的标记：右键/左键都在
 * {@link GPCommonEvents}（通用）与 {@link GPProjectionClient}
 * （客户端）里，这样服务端与客户端看到的是同一套交互顺序。</p>
 */
public class GPProjectorItem extends Item {

    public GPProjectorItem(Properties properties) {
        super(properties);
    }
}
