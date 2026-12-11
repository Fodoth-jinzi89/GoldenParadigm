package net.fodoth.skina.goldenparadigm.api.novel;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 小说书库。
 *
 * <p>客户端从 {@code assets/<namespace>/novels} 读取。书本只在客户端渲染，所以没有服务端那一份；
 * 书的内容随资源包热重载，不需要重启游戏。</p>
 *
 * <p>与结构库一样，这个类不 import 模组入口类，日志自己取 {@link LogUtils}，前缀统一为
 * {@code [GP-NOVEL]}。</p>
 */
public final class GPNovelBooks {

    public static final String DIRECTORY = "novels";
    private static final String SUFFIX = ".json";

    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile Snapshot snapshot = Snapshot.EMPTY;

    private GPNovelBooks() {
    }

    @Nullable
    public static GPNovelBook get(ResourceLocation id) {
        return snapshot.books().get(id);
    }

    @NotNull
    public static Map<ResourceLocation, GPNovelBook> books() {
        return snapshot.books();
    }

    public static int getVersion() {
        return snapshot.version();
    }

    /**
     * 解析全部小说书文件。不修改共享状态，可以在后台线程执行。
     */
    @NotNull
    public static Map<ResourceLocation, GPNovelBook> parseAll(ResourceManager manager) {
        Map<ResourceLocation, GPNovelBook> loaded = new LinkedHashMap<>();
        Map<ResourceLocation, Resource> resources =
                manager.listResources(DIRECTORY, path -> path.getPath().endsWith(SUFFIX));

        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            ResourceLocation file = entry.getKey();
            ResourceLocation id = bookId(file);
            if (id == null) {
                continue;
            }
            try (BufferedReader reader = entry.getValue().openAsReader()) {
                JsonElement root = JsonParser.parseReader(reader);
                GPNovelBook book = GPNovelBook.parse(root, id);
                loaded.put(id, book);
                LOGGER.info("[GP-NOVEL] book {}: {}", id, book.describe());
            } catch (Exception error) {
                LOGGER.error("[GP-NOVEL] failed to load book {}", id, error);
            }
        }
        return loaded;
    }

    /** 把解析结果整体装成新快照。表与版本号在同一次写里生效。 */
    public static synchronized void install(@NotNull Map<ResourceLocation, GPNovelBook> loaded) {
        snapshot = new Snapshot(Map.copyOf(loaded), snapshot.version() + 1);
    }

    @Nullable
    private static ResourceLocation bookId(ResourceLocation file) {
        String path = file.getPath();
        String prefix = DIRECTORY + "/";
        if (!path.startsWith(prefix) || !path.endsWith(SUFFIX)) {
            return null;
        }
        String name = path.substring(prefix.length(), path.length() - SUFFIX.length());
        if (name.isEmpty() || name.contains("/")) {
            LOGGER.warn("[GP-NOVEL] ignoring nested book file {}", file);
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(file.getNamespace(), name);
    }

    private record Snapshot(Map<ResourceLocation, GPNovelBook> books, int version) {
        private static final Snapshot EMPTY = new Snapshot(Map.of(), 0);
    }
}
