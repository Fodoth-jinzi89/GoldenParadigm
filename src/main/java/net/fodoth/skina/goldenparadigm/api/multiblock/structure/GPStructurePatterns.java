package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结构文件库。
 *
 * <p>服务端从 {@code data/<ns>/multiblock/structures} 读取，客户端从
 * {@code assets/<ns>/multiblock/structures} 读取；两边使用同一份解析器与同一张表。
 * 客户端那份只用于投影（第二阶段），服务端那份用于成型判定。</p>
 */
public final class GPStructurePatterns {

    public static final String DIRECTORY = "multiblock/structures";
    private static final String SUFFIX = ".json";

    /**
     * 表与版本号的不可变快照。
     *
     * <p>两者必须一起换：分开写的话，读者可能拿到新表配旧版本号（或反过来），
     * 主机就会漏掉一次重载。打包进一个 record 后，只剩一次 volatile 写。</p>
     */
    private record Snapshot(Map<ResourceLocation, GPStructurePattern> layouts, int version) {
        static final Snapshot EMPTY = new Snapshot(Map.of(), 0);
    }

    private static volatile Snapshot snapshot = Snapshot.EMPTY;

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
                GoldenParadigm.LOGGER.info("[GP-MB] structure {}: {}", id, pattern.describe());
            } catch (Exception error) {
                GoldenParadigm.LOGGER.error("[GP-MB] failed to load structure {}", id, error);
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
        snapshot = new Snapshot(Map.copyOf(loaded), snapshot.version() + 1);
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
            GoldenParadigm.LOGGER.warn("[GP-MB] ignoring nested structure file {}", file);
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(file.getNamespace(), name);
    }

    /** 服务端与客户端共用的 reload listener。 */
    public static final class ReloadListener
            extends SimplePreparableReloadListener<Map<ResourceLocation, GPStructurePattern>> {

        @Override
        protected @NotNull Map<ResourceLocation, GPStructurePattern> prepare(
                @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
            return parseAll(resourceManager);
        }

        @Override
        protected void apply(@NotNull Map<ResourceLocation, GPStructurePattern> loaded,
                             @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
            install(loaded);
        }
    }
}
