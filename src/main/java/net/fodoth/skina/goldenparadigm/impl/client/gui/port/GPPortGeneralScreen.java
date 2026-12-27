package net.fodoth.skina.goldenparadigm.impl.client.gui.port;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.GPPortControl;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButtonSprite;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/**
 * 通用输入/输出总成的窗口。
 *
 * <p>{@code gt_port_io_general} 是独立的一张图，而不是另外两张拉伸而来：总成同时持有内容和能量，
 * 所以它既需要存储网格，也需要槽体，还要第三块开关面板。若都从物品端口那张图画出来，每个常量都得
 * 带上三个条件偏移；用自己的一张图，数值就能保持字面量。</p>
 *
 * <p>它的条带比单种类面板低十一个像素，因此开关行、运行开关和槽体行都在各自坐标上重新切过——
 * 见下方常量。它们是一整套，而不是一个偏移量：对所有元素统一平移，等于假设美术是一起动的，
 * 而把画出来的面板放到光标不跟随之处，正是按钮看起来错位的原因。</p>
 */
public class GPPortGeneralScreen extends AbstractGPPortImplScreen {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "textures/gui/gt_port_io_general.png");

    /** 分格、穿透与频道三个开关共用的底板：三块面板画的是同一张图。 */
    private static final GPButtonSprite PLATE = new GPButtonSprite(44, 189, 21, 17, 65);

    private static final int STACK_ICON_V = 206;
    private static final int ACTIVE_ICON_V = 223;
    private static final int CHANNEL_ICON_V = 206;

    /** 槽体那一行，位于存储网格下方。 */
    private static final int TROUGH_X = 139;
    private static final int TROUGH_Y = 90;
    private static final int TROUGH_SPRITE_V = 189;

    /** 运行开关，其条带比单种类面板低十一个像素。 */
    private static final int RUN_Y = 106;
    private static final int RUN_ICON_V = 200;

    public GPPortGeneralScreen(AbstractGPPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected ResourceLocation sheet() {
        return TEXTURE;
    }

    @Override
    protected int sheetHeight() {
        return AbstractGPPortMenu.GENERAL_IMAGE_HEIGHT;
    }

    @Override
    protected List<GPPortControl> controls() {
        return List.of(GPPortControl.STACK_MODE, GPPortControl.ACTIVE,
                GPPortControl.ENERGY_CHANNEL);
    }

    @Override
    protected int switchPlateV() {
        return PLATE.v();
    }

    @Override
    protected int switchIconV(GPPortControl control) {
        return switch (control) {
            case STACK_MODE -> STACK_ICON_V;
            case ACTIVE -> ACTIVE_ICON_V;
            case ENERGY_CHANNEL -> CHANNEL_ICON_V;
        };
    }

    @Override
    protected int runY() {
        return RUN_Y;
    }

    @Override
    protected int runSpriteV() {
        return PLATE.v();
    }

    @Override
    protected int runIconV() {
        return RUN_ICON_V;
    }

    @Override
    protected void drawMiddle(GuiGraphics graphics) {
        drawStacks(graphics);
        drawRail(graphics);
        // 只有槽体，下面不带说明文字：这个窗口在名称旁写出了自己的字节与种类上限，
        // 在下面重复能量数字会成为窗口里唯一一处两种单位共用一列的地方。
        drawTrough(graphics, this.leftPos + TROUGH_X, this.topPos + TROUGH_Y, TROUGH_SPRITE_V);
    }

    /**
     * 槽体自身的提示框。
     *
     * <p>各开关自带说明，所以这里留给窗口处理的只剩非按钮的部分。</p>
     */
    @Override
    protected void renderExtraTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTroughTooltip(graphics,
                this.leftPos + TROUGH_X, this.topPos + TROUGH_Y, mouseX, mouseY);
    }

    /**
     * 容量读数：字节数与种类数，而不是格子数。
     *
     * <p>总成的两个上限正是玩家拿来比较的对象，两者都按紧凑阶梯格式化，使顶级数值仍然可读。
     * 两侧都从实体读取——上限由等级固定，已用数值足够小，能随方块更新一起到达。</p>
     */
    @Override
    protected void drawCapacity(GuiGraphics graphics) {
        String amount = GPEnergyFormat.format(this.menu.generalBytesUsed())
                + " / " + GPEnergyFormat.format(this.menu.generalBytes())
                + " " + Component.translatable("gui.goldenparadigm.port.bytes").getString();
        String types = this.menu.generalTypesUsed()
                + " / " + GPEnergyFormat.format(this.menu.generalTypes())
                + " " + Component.translatable("gui.goldenparadigm.port.types").getString();

        graphics.pose().pushPose();
        graphics.pose().translate(CAPTION_X, CAPTION_Y, 0.0F);
        graphics.pose().scale(CAPTION_SCALE, CAPTION_SCALE, 1.0F);
        graphics.drawString(this.font, amount, 0, 0, CAPTION_COLOUR, false);
        graphics.drawString(this.font, types, 0, this.font.lineHeight, CAPTION_COLOUR, false);
        graphics.pose().popPose();
    }
}
