package net.fodoth.skina.goldenparadigm.impl.client.gui.port;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButtonSprite;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButton;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPPortToggleTarget;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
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

    private static final int MODE_ICON_U_SINGLE = 44;
    private static final int MODE_ICON_U_MULTI = 65;
    private static final int MODE_ICON_V = 195;

    private static final int ACTIVE_ICON_U_PASSIVE = 44;
    private static final int ACTIVE_ICON_U_ACTIVE = 65;
    private static final int ACTIVE_ICON_V = 212;

    /**
     * 堆叠开关，位于右上角那块区域的第一块面板。
     *
     * <p>只在这里出现：能量端口没有可供条目跨占的格子，该设置在那里不控制任何东西，
     * 它的面板便让给了穿透开关。</p>
     */
    private final GPButton modeButton = new GPButton(
            new GPButtonSprite(44, 178, 21, 17, 65),
            new GPButtonSprite(44, MODE_ICON_V, 21, 17, 65),
            154, 27,
            () -> List.of(Component.translatable(this.menu.isSingleCellMode()
                    ? "gui.goldenparadigm.port.stack.single"
                    : "gui.goldenparadigm.port.stack.multi")));

    /**
     * 穿透开关，位于第二块面板。
     *
     * <p>把它排在堆叠开关之后，可以让这一行保持连续。</p>
     */
    private final GPButton activeButton = new GPButton(
            new GPButtonSprite(44, 178, 21, 17, 65),
            new GPButtonSprite(44, ACTIVE_ICON_V, 21, 17, 65),
            179, 27,
            () -> List.of(Component.translatable(this.menu.isActivePort()
                    ? "gui.goldenparadigm.port.active.on"
                    : "gui.goldenparadigm.port.active.off")));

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
    protected void drawMiddle(GuiGraphics graphics) {
        drawStacks(graphics);
        drawRail(graphics);
    }

    @Override
    protected void drawSwitches(GuiGraphics graphics, int mouseX, int mouseY) {
        drawModeButton(graphics, mouseX, mouseY);
        drawActiveButton(graphics, mouseX, mouseY);
    }

    @Override
    protected List<GPButton> switches() {
        return List.of(this.modeButton, this.activeButton);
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
        if (this.activeButton.hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            toggle(GPPortToggleTarget.ACTIVE);
            return true;
        }
        return false;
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

    /** 堆叠开关：先画底板，再画当前模式对应的图标。 */
    private void drawModeButton(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean held = isPressed(this.leftPos + this.modeButton.x(),
                this.topPos + this.modeButton.y(),
                this.modeButton.width(), this.modeButton.height(), mouseX, mouseY);
        int iconU = this.menu.isSingleCellMode() ? MODE_ICON_U_SINGLE : MODE_ICON_U_MULTI;
        this.modeButton.draw(graphics, TEXTURE, held, iconU, MODE_ICON_V,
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
}
