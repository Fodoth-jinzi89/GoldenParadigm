package net.fodoth.skina.goldenparadigm.compat.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;
import net.fodoth.skina.goldenparadigm.api.novel.gui.GPNovelScreen;

/**
 * 小说书是纯阅读界面，不允许 EMI 的侧栏/搜索框盖在书页上。
 *
 * <p>EMI 用排除区计算可用屏幕空间；把整本书登记为排除区后，侧栏没有可放置的位置。</p>
 */
@EmiEntrypoint
public final class GPNovelEmiPlugin implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        registry.addExclusionArea(GPNovelScreen.class, (screen, consumer) ->
                consumer.accept(new Bounds(0, 0, screen.width, screen.height)));
    }
}
