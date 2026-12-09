package net.fodoth.skina.goldenparadigm.impl.client.gui;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.host.AbstractGPHostScreen;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.util.GPEnergyFormat;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 进阶反应釜的窗口：同一套布局，换一张面板图与并行控件。 */
public class GPAdvancedReactorScreen extends AbstractGPHostScreen {

    public GPAdvancedReactorScreen(GPMultiblockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "textures/gui/advanced_chemical_plant_gui.png");
    }

    @Override
    protected ItemStack parallelIcon() {
        return new ItemStack(GPItems.CONTROL_CIRCUIT_PARALLEL_4X.get());
    }

    @Override
    protected Component parallelCeilingLabel() {
        return Component.translatable("gui.goldenparadigm.chemical_reactor.sidebar.parallel.max_4x",
                GPEnergyFormat.formatExpanded(this.menu.getMachineParallelCeiling()));
    }
}
