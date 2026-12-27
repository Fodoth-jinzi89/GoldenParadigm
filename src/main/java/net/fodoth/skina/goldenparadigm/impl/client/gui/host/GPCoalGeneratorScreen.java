package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.GPHostModule;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/** 燃煤发电机的窗口：换面板图，仅保留锁定 / 销毁 / 隔离模块，状态行显示燃料缓存。 */
public class GPCoalGeneratorScreen extends AbstractGPHostImplScreen {

    public GPCoalGeneratorScreen(AbstractGPHostMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "textures/gui/coal_generator_screen.png");
    }

    /** 固定 1 并行、无法超频，也没有批量模式：只保留三个附加按钮。 */
    @Override
    protected List<GPHostModule> modules() {
        return List.of(
                GPHostModule.LOCK_RECIPE,
                GPHostModule.VOID_OUTPUT,
                GPHostModule.ISOLATE_INPUT);
    }

    @Override
    protected Component processingLine() {
        return Component.translatable("gui.goldenparadigm.coal_generator.fuel_buffer",
                GPEnergyFormat.formatExpandedWithUnit(this.menu.getFuelBuffer(), "FE"));
    }
}
