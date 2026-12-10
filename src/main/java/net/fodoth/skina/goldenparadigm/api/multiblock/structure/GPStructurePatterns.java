package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结构文件库。
 *
 * <p>服务端从 {@code data/<ns>/multiblock/structures} 读取，客户端从
 * {@code assets/<ns>/multiblock/structures} 读取；两边使用同一份解析器与同一张表。
 * 客户端那份只用于投影（第二阶段），服务端那份用于成型判定。</p>
 *
 * <p>日志取自 {@code LogUtils}，而不再经主模组类的 {@code LOGGER}：否则这个 api 类必须 import
 * 主模组类，结构包也就跟着实现侧一起被拖进来了。日志前缀 {@code [GP-MB]} 保留，
 * 无论在哪个 logger 名下，grep 起来仍是同一条线。</p>
 */
public final class GPStructurePatterns {

    public static final String DIRECTORY = "multiblock/structures";
    private static final String SUFFIX = ".json";

    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile GPStructureSnapshot snapshot = GPStructureSnapshot.EMPTY;

    private GPStructurePatterns() {
    }

    @Nullable
    public static GPStructurePattern layout(ResourceLocation id) {
        return snapshot.layouts().get(id);
    }

    @Nullable
    public static GPStructurePattern getPattern(ResourceLocation id) {
        return snapshot.layouts().get(id);
    }

    public static int getVersion() {
        return snapshot.version();
    }

    /**
     * 解析全部结构文件。不修改共享状态，可以在后台线程执行。
     *
     * @return 按结构 id 索引的解析结果，总是非 {@code null}
     */
    @NotNull
    public static Map<ResourceLocation, GPStructurePattern> parseAll(ResourceManager manager) {
        Map<ResourceLocation, GPStructurePattern> loaded = new LinkedHashMap<>();
        Map<ResourceLocation, Resource> resources =
                manager.listResources(DIRECTORY, path -> path.getPath().endsWith(SUFFIX));

        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            ResourceLocation file = entry.getKey();
            ResourceLocation id = structureId(file);
            if (id == null) {
                continue;
            }
            try (BufferedReader reader = entry.getValue().openAsReader()) {
                JsonElement root = JsonParser.parseReader(reader);
                GPStructurePattern pattern = GPStructurePattern.parse(root);
                loaded.put(id, pattern);
                LOGGER.info("[GP-MB] structure {}: {}", id, pattern.describe());
            } catch (Exception error) {
                LOGGER.error("[GP-MB] failed to load structure {}", id, error);
            }
        }
        return loaded;
    }

    /**
     * 把解析结果整体装成新快照。表与版本号在同一次写里生效。
     *
     * <p>{@code synchronized} 只为串行化版本号的读-改-写；读者不加锁，
     * 只做一次 volatile 读，所以不会阻塞它们。</p>
     */
    public static synchronized void install(@NotNull Map<ResourceLocation, GPStructurePattern> loaded) {
        snapshot = new GPStructureSnapshot(Map.copyOf(loaded), snapshot.version() + 1);
    }

    @Nullable
    private static ResourceLocation structureId(ResourceLocation file) {
        String path = file.getPath();
        String prefix = DIRECTORY + "/";
        if (!path.startsWith(prefix) || !path.endsWith(SUFFIX)) {
            return null;
        }
        String name = path.substring(prefix.length(), path.length() - SUFFIX.length());
        if (name.isEmpty() || name.contains("/")) {
            LOGGER.warn("[GP-MB] ignoring nested structure file {}", file);
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(file.getNamespace(), name);
    }
}
