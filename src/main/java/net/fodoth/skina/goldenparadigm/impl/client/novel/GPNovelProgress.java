package net.fodoth.skina.goldenparadigm.impl.client.novel;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** 客户端小说阅读进度，按书的 id 保存当前对开页。 */
public final class GPNovelProgress {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FILE_NAME = "goldenparadigm-novel-progress.json";

    private static final Map<String, Integer> PAGES = new LinkedHashMap<>();
    private static boolean loaded;

    private GPNovelProgress() {
    }

    public static int load(GPNovelBook book) {
        load();
        Integer saved = PAGES.get(book.id().toString());
        if (saved == null) {
            return 0;
        }
        int maxStart = book.pageCount() == 0 ? 0 : ((book.pageCount() - 1) / 2) * 2;
        int page = Math.max(0, Math.min(saved, maxStart));
        return (page & 1) == 0 ? page : page - 1;
    }

    public static void save(GPNovelBook book, int page) {
        load();
        int evenPage = Math.max(0, page & ~1);
        if (PAGES.getOrDefault(book.id().toString(), -1) == evenPage) {
            return;
        }
        PAGES.put(book.id().toString(), evenPage);
        write();
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;

        Path file = file();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                return;
            }
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonPrimitive()
                        && entry.getValue().getAsJsonPrimitive().isNumber()) {
                    PAGES.put(entry.getKey(), entry.getValue().getAsInt());
                }
            }
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("[GP-NOVEL] failed to read progress file {}", file, error);
        }
    }

    private static void write() {
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            JsonObject root = new JsonObject();
            for (Map.Entry<String, Integer> entry : PAGES.entrySet()) {
                root.addProperty(entry.getKey(), entry.getValue());
            }
            Files.writeString(file, GSON.toJson(root) + "\n", StandardCharsets.UTF_8);
        } catch (IOException error) {
            LOGGER.warn("[GP-NOVEL] failed to write progress file {}", file, error);
        }
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }
}
