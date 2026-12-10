package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 基础反应釜的窗口：沿用主机模板的默认面板图、默认超频与并行控件。 */
public class GPBasicChemicalReactorScreen extends AbstractGPHostImplScreen {

    public GPBasicChemicalReactorScreen(AbstractGPHostMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }
}
