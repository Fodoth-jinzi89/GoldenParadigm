package net.fodoth.skina.goldenparadigm.compat.emi;

import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** 允许从 EMI 拖动任意物品到建筑手杖界面的标记格。 */
public final class GPJizhiStaffEmiDragHandler
        implements EmiDragDropHandler<GPJizhiStaffScreen> {

    @Override
    public boolean dropStack(GPJizhiStaffScreen screen, EmiIngredient ingredient,
                             int x, int y) {
        if (!screen.isMarkSlotAt(x, y)) {
            return false;
        }
        ItemStack stack = firstItem(ingredient);
        if (stack.isEmpty()) {
            return false;
        }
        screen.setMarkedItem(stack);
        return true;
    }

    @Override
    public void render(GPJizhiStaffScreen screen, EmiIngredient ingredient,
                       GuiGraphics graphics, int x, int y, float delta) {
        if (firstItem(ingredient).isEmpty()) {
            return;
        }
        Rect2i area = screen.markSlotArea();
        graphics.fill(area.getX(), area.getY(),
                area.getX() + area.getWidth(), area.getY() + area.getHeight(), 0x80FFFFFF);
    }

    private static ItemStack firstItem(EmiIngredient ingredient) {
        for (EmiStack stack : ingredient.getEmiStacks()) {
            ItemStack item = stack.getItemStack();
            if (!item.isEmpty() && item.getItem() instanceof BlockItem) {
                return item;
            }
        }
        return ItemStack.EMPTY;
    }
}
