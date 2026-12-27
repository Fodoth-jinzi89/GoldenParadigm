package net.fodoth.skina.goldenparadigm.impl.client.gui.port;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.GPPortControl;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/**
 * 物品或流体端口的窗口。
 *
 * <p>{@code gt_port_io} 带有一个 3×3 的存储网格及其滚动条，以及适用于它的两个开关：
 * 条目是否跨占多个格子，以及端口是否穿透。</p>
 */
public class GPPortIOScreen extends AbstractGPPortImplScreen {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "textures/gui/gt_port_io.png");

    public GPPortIOScreen(AbstractGPPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation sheet() {
        return TEXTURE;
    }

    @Override
    protected int sheetHeight() {
        return AbstractGPPortMenu.IMAGE_HEIGHT;
    }

    @Override
    protected List<GPPortControl> controls() {
        return List.of(GPPortControl.STACK_MODE, GPPortControl.ACTIVE);
    }

    @Override
    protected void drawMiddle(GuiGraphics graphics) {
        drawStacks(graphics);
        drawRail(graphics);
    }

    /**
     * 容量读数：已存量对端口可容纳量，用紧凑的阶梯单位表示，使高等级的数字仍然可读，
     * 另外还有九个格子中被占用了几个。
     */
    @Override
    protected void drawCapacity(GuiGraphics graphics) {
        String unit = this.menu.kind() == GPPortKind.FLUID ? " mB" : "";
        String amount = GPEnergyFormat.format(this.menu.syncedAmount())
                + " / " + GPEnergyFormat.format(this.menu.syncedCapacity()) + unit;
        String cells = this.menu.usedCells() + " / " + this.menu.totalCells() + " "
                + Component.translatable("gui.goldenparadigm.port.cells").getString();

        graphics.pose().pushPose();
        graphics.pose().translate(CAPTION_X, CAPTION_Y, 0.0F);
        graphics.pose().scale(CAPTION_SCALE, CAPTION_SCALE, 1.0F);
        graphics.drawString(this.font, amount, 0, 0, CAPTION_COLOUR, false);
        graphics.drawString(this.font, cells, 0, this.font.lineHeight, CAPTION_COLOUR, false);
        graphics.pose().popPose();
    }
}
