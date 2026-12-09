package net.fodoth.skina.goldenparadigm.impl.client.gui;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.host.AbstractGPHostScreen;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 真空冷冻机的窗口：基础釜布局，换一张面板图。 */
public class GPVacuumCoolerScreen extends AbstractGPHostScreen {

    public GPVacuumCoolerScreen(GPMultiblockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "textures/gui/vacuum_cooler_screen.png");
    }
}
