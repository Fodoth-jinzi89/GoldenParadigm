package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** 允许从 JEI 拖动任意物品到建筑手杖界面的标记格。 */
public final class GPJizhiStaffJeiGhostHandler
        implements IGhostIngredientHandler<GPJizhiStaffScreen> {

    @Override
    public <I> List<Target<I>> getTargetsTyped(GPJizhiStaffScreen screen,
                                                ITypedIngredient<I> ingredient,
                                                boolean doStart) {
        Optional<ItemStack> stack = ingredient.getItemStack();
        if (stack.isEmpty() || stack.get().isEmpty()
                || !(stack.get().getItem() instanceof BlockItem)) {
            return List.of();
        }
        return List.of(new Target<I>() {
            @Override
            public Rect2i getArea() {
                return screen.markSlotArea();
            }

            @Override
            public void accept(I value) {
                if (value instanceof ItemStack item && !item.isEmpty()) {
                    screen.setMarkedItem(item);
                }
            }
        });
    }

    @Override
    public void onComplete() {
    }
}
