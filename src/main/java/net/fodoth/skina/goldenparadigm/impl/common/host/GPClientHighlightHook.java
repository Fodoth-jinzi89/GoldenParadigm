package net.fodoth.skina.goldenparadigm.impl.common.host;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端通知客户端高亮方块与转向的公共钩子。
 *
 * <p>客户端在启动时安装 {@code GPStructureHighlight}，服务端类路径不需要解析任何客户端类。</p>
 */
public final class GPClientHighlightHook {

    @FunctionalInterface
    public interface Handler {
        void highlight(BlockPos pos, ResourceLocation dimension);
    }

    @Nullable
    private static Handler handler;

    private GPClientHighlightHook() {
    }

    public static void install(@Nullable Handler handler) {
        GPClientHighlightHook.handler = handler;
    }

    public static void highlight(BlockPos pos, ResourceLocation dimension) {
        Handler current = handler;
        if (current != null) {
            current.highlight(pos, dimension);
        }
    }
}
