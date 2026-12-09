package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 结构页右下角的重设按钮：点击后把所有机壳恢复为默认，并重置视角、选中与列表。
 */
public final class GPStructureResetButton extends Widget {

    private static final int SIZE = 12;
    private static final Component LABEL = Component.literal("R");
    private static final Component TOOLTIP =
            Component.translatable("gui.goldenparadigm.structure.reset");

    private final int x;
    private final int y;
    private final Runnable action;

    public GPStructureResetButton(int x, int y, Runnable action) {
        this.x = x;
        this.y = y;
        this.action = action;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, SIZE, SIZE);
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        this.action.run();
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        boolean hovered = getBounds().contains(mouseX, mouseY);
        graphics.fill(this.x, this.y, this.x + SIZE, this.y + SIZE,
                hovered ? 0xFF6E6E6E : 0xFF565656);
        graphics.fill(this.x, this.y, this.x + SIZE, this.y + 1, 0xFF2B2B2B);
        graphics.fill(this.x, this.y + SIZE - 1, this.x + SIZE, this.y + SIZE, 0xFF2B2B2B);
        graphics.fill(this.x, this.y, this.x + 1, this.y + SIZE, 0xFF2B2B2B);
        graphics.fill(this.x + SIZE - 1, this.y, this.x + SIZE, this.y + SIZE, 0xFF2B2B2B);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, LABEL, this.x + (SIZE - font.width(LABEL)) / 2,
                this.y + 2, 0xFFFFFFFF, false);
    }

    /** 交给 EMI 在最后统一绘制，否则会被配方树按钮盖住。 */
    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        if (!getBounds().contains(mouseX, mouseY)) {
            return List.of();
        }
        return List.of(ClientTooltipComponent.create(TOOLTIP.getVisualOrderText()));
    }
}
