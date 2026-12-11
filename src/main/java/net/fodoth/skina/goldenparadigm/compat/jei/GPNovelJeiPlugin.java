package net.fodoth.skina.goldenparadigm.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.novel.gui.GPNovelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;

/**
 * 小说书界面不显示 JEI 的配方/书签面板。
 *
 * <p>JEI 用 {@code getGuiExtraAreas} 计算它不该覆盖的区域；把整本书作为排除区，
 * 面板就没有可绘制的位置。</p>
 */
@JeiPlugin
public final class GPNovelJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "novel");

    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerGuiHandlers(@NotNull IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public Collection<Rect2i> getGuiExtraAreas() {
                Screen screen = Minecraft.getInstance().screen;
                if (screen instanceof GPNovelScreen) {
                    return List.of(new Rect2i(0, 0, screen.width, screen.height));
                }
                return List.of();
            }
        });
    }
}
