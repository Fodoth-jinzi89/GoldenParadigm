package net.fodoth.skina.goldenparadigm.api.novel;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * 小说书库的客户端 reload listener。
 *
 * <p>书的内容只影响渲染，不需要在服务端保留；客户端资源重载时重新解析即可。</p>
 */
public class GPNovelBookReloadListener
        extends SimplePreparableReloadListener<Map<ResourceLocation, GPNovelBook>> {

    @Override
    protected @NotNull Map<ResourceLocation, GPNovelBook> prepare(
            @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        return GPNovelBooks.parseAll(resourceManager);
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, GPNovelBook> loaded,
                         @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        GPNovelBooks.install(loaded);
    }
}
