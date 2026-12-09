package net.fodoth.skina.goldenparadigm.impl.client.gui;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.host.AbstractGPHostScreen;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 基础反应釜的窗口：沿用主机模板的默认面板图、默认超频与并行控件。 */
public class GPBasicChemicalReactorScreen extends AbstractGPHostScreen {

    public GPBasicChemicalReactorScreen(GPMultiblockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }
}
