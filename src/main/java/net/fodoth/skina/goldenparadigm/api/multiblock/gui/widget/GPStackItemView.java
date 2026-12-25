package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 未注册转换钩子时物品条目的兜底视图。
 *
 * <p>只有查看器缺席才会走到这里：那时没有任何查看器语义可用，因此只需画得出图标、
 * 报得出名字，不必也不该牵扯 EMI 之类的东西。</p>
 */
record GPStackItemView(ItemStack item) implements IGPStackIngredientView {

    @Override
    public boolean isEmpty() {
        return this.item.isEmpty();
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta) {
        graphics.renderItem(this.item, x, y);
        graphics.renderItemDecorations(Minecraft.getInstance().font,
                this.item.copyWithCount(1), x, y);
        if (this.item.getCount() > 1) {
            GPStackCell.drawItemAmount(graphics, Minecraft.getInstance().font,
                    this.item.getCount(), x, y);
        }
    }

    @Override
    public List<Component> tooltip() {
        return this.item.isEmpty() ? List.of() : List.of(this.item.getHoverName());
    }
}
