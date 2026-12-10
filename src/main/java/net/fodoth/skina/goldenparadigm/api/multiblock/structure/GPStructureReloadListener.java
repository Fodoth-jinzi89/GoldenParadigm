package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * 服务端与客户端共用的 reload listener。
 *
 * <p>原先写作 {@code GPStructureReloadListener} 嵌套类，扁平化后独立成文件。</p>
 *
 * <p>不标 {@code final}：两个钩子 {@link #prepare} 与 {@link #apply} 都是 {@code protected}，
 * 下游若想把别的表一起装进同一次重载，直接继承并覆盖它们即可。</p>
 */
public class GPStructureReloadListener
        extends SimplePreparableReloadListener<Map<ResourceLocation, GPStructurePattern>> {

    @Override
    protected @NotNull Map<ResourceLocation, GPStructurePattern> prepare(
            @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        return GPStructurePatterns.parseAll(resourceManager);
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, GPStructurePattern> loaded,
                         @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        GPStructurePatterns.install(loaded);
    }
}
