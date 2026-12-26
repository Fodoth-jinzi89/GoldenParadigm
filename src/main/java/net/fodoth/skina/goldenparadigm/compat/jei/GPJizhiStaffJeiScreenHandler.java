package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.client.gui.screens.Screen;

/** 向 JEI 声明手杖界面的 GUI 区域；背包槽位交给 JEI 原生的容器槽位处理。 */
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
}
