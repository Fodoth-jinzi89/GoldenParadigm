package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.runtime.IClickableIngredient;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** 向 JEI 声明手杖界面的 GUI 区域、鼠标下物品与 R/U 配方跳转。 */
public final class GPJizhiStaffJeiScreenHandler
        implements IScreenHandler<GPJizhiStaffScreen> {

    @Override
    public IGuiProperties apply(GPJizhiStaffScreen screen) {
        return new IGuiProperties() {
            @Override
            public Class<? extends Screen> screenClass() {
                return GPJizhiStaffScreen.class;
            }

            @Override
            public int guiLeft() {
                return screen.panelLeft();
            }

            @Override
            public int guiTop() {
                return screen.panelTop();
            }

            @Override
            public int guiXSize() {
                return screen.panelWidth();
            }

            @Override
            public int guiYSize() {
                return screen.panelHeight();
            }

            @Override
            public int screenWidth() {
                return screen.width;
            }

            @Override
            public int screenHeight() {
                return screen.height;
            }
        };
    }

    @Override
    public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
            IClickableIngredientFactory factory, GPJizhiStaffScreen screen,
            double mouseX, double mouseY) {
        GPJizhiStaffScreen.SlotHit hit = screen.hoveredItemAt(mouseX, mouseY);
        if (hit == null || hit.stack().isEmpty()) {
            return Optional.empty();
        }
        ItemStack stack = hit.stack();
        Optional<IClickableIngredient<ItemStack>> clickable = factory.createBuilder(stack)
                .buildWithArea(hit.x(), hit.y(), 16, 16);
        return clickable.map(ingredient -> (IClickableIngredient<?>) ingredient);
    }
}
