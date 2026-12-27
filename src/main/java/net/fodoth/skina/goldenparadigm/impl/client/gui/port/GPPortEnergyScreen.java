package net.fodoth.skina.goldenparadigm.impl.client.gui.port;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.GPPortControl;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/**
 * 专用能量舱室的窗口。
 *
 * <p>{@code gt_port_energy} 用一个竖直槽体取代存储网格，而由于没有格子可供条目跨占，它只带穿透
 * 开关——并且放在第一块面板上，因为它前面没有别的东西。</p>
 */
public class GPPortEnergyScreen extends AbstractGPPortImplScreen {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "textures/gui/gt_port_energy.png");

    /** 竖直槽体，以及为它填充所用的精灵图。 */
    private static final int TROUGH_X = 82;
    private static final int TROUGH_Y = 32;
    private static final int TROUGH_SPRITE_V = 178;

    /**
     * 槽体下方四行说明文字，与槽体左对齐。
     *
     * <p>两个标题加两个数值：已存多少，以及端口以多快的速度继续接收。它们从槽体自身的左边缘开始，
     * 于是进度条和这块文字读起来是一列。</p>
     */
    private static final int ENERGY_TEXT_X = 82;
    private static final int ENERGY_TEXT_TOP = 46;

    public GPPortEnergyScreen(AbstractGPPortMenu menu, Inventory inventory, Component title) {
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
        return List.of(GPPortControl.ACTIVE);
    }

    @Override
    protected boolean scrolls() {
        return false;
    }

    @Override
    protected void drawMiddle(GuiGraphics graphics) {
        drawTrough(graphics, this.leftPos + TROUGH_X, this.topPos + TROUGH_Y, TROUGH_SPRITE_V);
        drawEnergyCaptions(graphics);
    }

    /**
     * 名称旁的容量读数。
     *
     * <p>能量舱室改为把数字印在槽体下方的四行说明里，所以名称旁的读数留空，而不是把同样的两个数字
     * 在两处重复一遍。</p>
     */
    @Override
    protected void drawCapacity(GuiGraphics graphics) {
    }

    /**
     * 槽体下方四行说明文字，与槽体左对齐。
     *
     * <p>两个数值都走翻译，单位也不例外：端口窗口与机器提示框必须把“1.06 kFE/t”写成同一副样子，
     * 而这种措辞只能有一个出处。</p>
     */
    private void drawEnergyCaptions(GuiGraphics graphics) {
        Component storedText = Component.translatable("gui.goldenparadigm.port.energy.stored_value",
                GPEnergyFormat.formatWithUnit(this.menu.syncedAmount(), "FE"),
                GPEnergyFormat.formatWithUnit(this.menu.syncedCapacity(), "FE"));
        Component rateText = Component.translatable("gui.goldenparadigm.port.energy.rate_value",
                GPEnergyFormat.formatWithUnit(this.menu.syncedRate(), "FE/t"));

        int x = this.leftPos + ENERGY_TEXT_X;
        int headingLine = this.font.lineHeight;
        int scaledLine = Math.round(headingLine * CAPTION_SCALE);
        int spacing = 1;
        int cursor = this.topPos + ENERGY_TEXT_TOP;

        graphics.drawString(this.font,
                Component.translatable("gui.goldenparadigm.port.energy.stored"),
                x, cursor, CAPTION_COLOUR, false);
        cursor += headingLine + spacing;

        graphics.pose().pushPose();
        graphics.pose().translate(x, cursor, 0.0F);
        graphics.pose().scale(CAPTION_SCALE, CAPTION_SCALE, 1.0F);
        graphics.drawString(this.font, storedText, 0, 0, CAPTION_COLOUR, false);
        graphics.pose().popPose();
        cursor += scaledLine + spacing;

        // 速率读起来取决于端口朝向：输入舱室把能量收进来，发电机舱室把它推出去，
        // 两者都叫“最大输入”会让一半的端口标错。
        boolean output = this.menu.port() != null
                && this.menu.port().mode() == GPPortMode.OUTPUT;
        graphics.drawString(this.font,
                Component.translatable(output
                        ? "gui.goldenparadigm.port.energy.output"
                        : "gui.goldenparadigm.port.energy.input"),
                x, cursor, CAPTION_COLOUR, false);
        cursor += headingLine + spacing;

        graphics.pose().pushPose();
        graphics.pose().translate(x, cursor, 0.0F);
        graphics.pose().scale(CAPTION_SCALE, CAPTION_SCALE, 1.0F);
        graphics.drawString(this.font, rateText, 0, 0, CAPTION_COLOUR, false);
        graphics.pose().popPose();
    }
}
