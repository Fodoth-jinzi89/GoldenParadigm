package net.fodoth.skina.goldenparadigm.impl.client.gui.port;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPPortScreen;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 按端口种类挑选对应的界面。
 *
 * <p>三种端口共用同一个菜单类型——差异由端口实体自身携带，因此注册处只有一个挂钩，分支收在这里。
 * 物品端口与流体端口共用一个窗口：两者的面板是同一张画，只有数量旁边的单位不同。</p>
 */
public final class GPPortScreens {

    private GPPortScreens() {
    }

    public static AbstractGPPortScreen create(AbstractGPPortMenu menu, Inventory inventory, Component title) {
        return switch (menu.kind()) {
            case ENERGY -> new GPPortEnergyScreen(menu, inventory, title);
            case GENERAL -> new GPPortGeneralScreen(menu, inventory, title);
            default -> new GPPortIOScreen(menu, inventory, title);
        };
    }
}
