package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 机壳加工厂的窗口：基础釜布局，换一张面板图。 */
public class GPShellFactoryScreen extends AbstractGPHostImplScreen {

    public GPShellFactoryScreen(AbstractGPHostMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "textures/gui/shell_factory_screen.png");
    }
}
