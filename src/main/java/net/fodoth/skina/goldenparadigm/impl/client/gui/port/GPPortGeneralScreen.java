package net.fodoth.skina.goldenparadigm.impl.client.gui.port;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButtonSprite;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButton;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPPortToggleTarget;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;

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

    /**
     * 分格模式开关，位于右上角那块区域的第一块面板。
     *
     * <p>它是堆叠开关在总成上的对应物，但回答的是另一个问题：每个种类能否铺满全部格子，
     * 还是这些格子在四种之间分掉。同样的面板，不同的说法。</p>
     */
    private static final GPButtonSprite PLATE = new GPButtonSprite(44, 189, 21, 17, 65);

    private static final int MODE_ICON_U_SINGLE = 44;
    private static final int MODE_ICON_U_MULTI = 65;
    private static final int MODE_ICON_V = 206;

    private static final int ACTIVE_ICON_U_PASSIVE = 44;
    private static final int ACTIVE_ICON_U_ACTIVE = 65;
    private static final int ACTIVE_ICON_V = 223;

    private static final int CHANNEL_ICON_U_JOINS = 86;
    private static final int CHANNEL_ICON_U_ISOLATED = 107;
    private static final int CHANNEL_ICON_V = 206;

    /**
     * 分格模式开关，位于右上角那块区域的第一块面板。
     *
     * <p>它是堆叠开关在总成上的对应物，但回答的是另一个问题：每个种类能否铺满全部格子，
     * 还是这些格子在四种之间分掉。同样的面板，不同的说法。</p>
     */
    private final GPButton modeButton = new GPButton(PLATE, PLATE, 154, 27,
            () -> List.of(Component.translatable(this.menu.isSingleCellMode()
                    ? "gui.goldenparadigm.port.split.on"
                    : "gui.goldenparadigm.port.split.off")));

    /**
     * 穿透开关，位于第二块面板。
     *
     * <p>它保留自己的面板：总成仍然有物品栏和槽体可供管道接触，所以频道开关排在它下面，
     * 而不是顶替它的位置。</p>
     */
    private final GPButton activeButton = new GPButton(PLATE, PLATE, 179, 27,
            () -> List.of(Component.translatable(this.menu.isActivePort()
                    ? "gui.goldenparadigm.port.active.on"
                    : "gui.goldenparadigm.port.active.off")));

    /**
     * 频道参与开关，位于第二行的第一块面板。
     *
     * <p>它回答的是该部件在频道里算作能量输入舱室还是发电机舱室，这决定了是加入一对同级端口
     * （以及随之而来的翻倍），还是成为一个机器不从其取电的部件。用四条字符串而不是两条：
     * 答案还取决于方向。</p>
     */
    private final GPButton channelButton = new GPButton(PLATE, PLATE, 154, 48,
            () -> List.of(this.channelTooltip()));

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

    @Override
    protected void drawSwitches(GuiGraphics graphics, int mouseX, int mouseY) {
        drawModeButton(graphics, mouseX, mouseY);
        drawChannelButton(graphics, mouseX, mouseY);
        drawActiveButton(graphics, mouseX, mouseY);
    }

    @Override
    protected List<GPButton> switches() {
        return List.of(this.modeButton, this.channelButton, this.activeButton);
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

    @Override
    protected boolean clickSwitch(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (this.modeButton.hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            toggle(GPPortToggleTarget.STACK_MODE);
            return true;
        }
        if (this.channelButton.hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            toggle(GPPortToggleTarget.ENERGY_CHANNEL);
            return true;
        }
        if (this.activeButton.hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            toggle(GPPortToggleTarget.ACTIVE);
            return true;
        }
        return false;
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

    /** 分格模式开关：先画底板，再画当前模式对应的图标。 */
    private void drawModeButton(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean held = isPressed(this.leftPos + this.modeButton.x(),
                this.topPos + this.modeButton.y(),
                this.modeButton.width(), this.modeButton.height(), mouseX, mouseY);
        int iconU = this.menu.isSingleCellMode() ? MODE_ICON_U_SINGLE : MODE_ICON_U_MULTI;
        this.modeButton.draw(graphics, TEXTURE, held, iconU, MODE_ICON_V,
                this.leftPos, this.topPos);
    }

    /**
     * 频道参与开关：先画面板，再画当前状态对应的图标。
     *
     * <p>面板表现的是按下，而不是设置——与运行开关遵循同一条规则。两种状态共用一个图标位置，
     * 所以图案说的是开关<em>是什么</em>，面板说的是光标是否在它上面。</p>
     */
    private void drawChannelButton(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean held = isPressed(this.leftPos + this.channelButton.x(),
                this.topPos + this.channelButton.y(),
                this.channelButton.width(), this.channelButton.height(), mouseX, mouseY);
        int iconU = this.menu.joinsEnergyChannel()
                ? CHANNEL_ICON_U_JOINS : CHANNEL_ICON_U_ISOLATED;
        this.channelButton.draw(graphics, TEXTURE, held, iconU, CHANNEL_ICON_V,
                this.leftPos, this.topPos);
    }

    /** 穿透开关：先画底板，再画当前状态对应的图标。 */
    private void drawActiveButton(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean held = isPressed(this.leftPos + this.activeButton.x(),
                this.topPos + this.activeButton.y(),
                this.activeButton.width(), this.activeButton.height(), mouseX, mouseY);
        int iconU = this.menu.isActivePort() ? ACTIVE_ICON_U_ACTIVE : ACTIVE_ICON_U_PASSIVE;
        this.activeButton.draw(graphics, TEXTURE, held, iconU, ACTIVE_ICON_V,
                this.leftPos, this.topPos);
    }

    /**
     * 频道开关的措辞。
     *
     * <p>用四条字符串而不是两条：答案同样取决于方向，因为该部件在向机器供能时作为能量输入舱室
     * 加入频道，而在从机器取能时作为发电机舱室加入。</p>
     */
    private Component channelTooltip() {
        boolean output = this.menu.mode() == GPPortMode.OUTPUT;
        boolean joins = this.menu.joinsEnergyChannel();
        String key;
        if (output) {
            key = joins ? "gui.goldenparadigm.port.channel.joins.dynamo"
                    : "gui.goldenparadigm.port.channel.isolated.dynamo";
        } else {
            key = joins ? "gui.goldenparadigm.port.channel.joins.hatch"
                    : "gui.goldenparadigm.port.channel.isolated.hatch";
        }
        return Component.translatable(key);
    }
}
