package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;

/** 端口窗口的实现：只绑定注册的菜单类型，布局与同步全部在 {@link AbstractGPPortMenu}。 */
public class GPPortMenu extends AbstractGPPortMenu {

    public GPPortMenu(int id, Inventory inventory, BlockPos pos, GPPortKind kind, int slots) {
        super(GPMenus.PORT.get(), id, inventory, pos, kind, slots);
    }
}
