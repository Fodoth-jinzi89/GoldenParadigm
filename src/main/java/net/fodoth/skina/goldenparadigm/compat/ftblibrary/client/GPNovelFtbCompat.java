package net.fodoth.skina.goldenparadigm.compat.ftblibrary.client;

import net.fodoth.skina.goldenparadigm.api.novel.gui.GPNovelScreen;
import net.neoforged.fml.ModList;

/**
 * FTB Library 的侧边栏按钮组会绘制在部分界面上；小说书是纯阅读界面，不需要这些按钮。
 *
 * <p>与 GoldenTweaks 中的 {@code GTFtbSidebarBlacklist} 一样，把屏幕类名登记进 FTB 的
 * 侧边栏黑名单。FTB 的具名类型放在内层类里，未安装 FTB Library 时不会解析。</p>
 */
public final class GPNovelFtbCompat {

    private static final String NOVEL_SCREEN = GPNovelScreen.class.getName();

    private GPNovelFtbCompat() {
    }

    public static void install() {
        if (ModList.get().isLoaded("ftblibrary")) {
            Inner.install();
        }
    }

    private static final class Inner {

        private Inner() {
        }

        private static void install() {
            dev.ftb.mods.ftblibrary.api.client.FTBLibraryClientApi.get()
                    .addSidebarScreenBlacklist(NOVEL_SCREEN);
        }
    }
}
