package net.fodoth.skina.goldenparadigm.api.novel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 一本小说书的不可变模型。
 *
 * <p>JSON 文件放在 {@code assets/<namespace>/novels/<name>.json}，由
 * {@link GPNovelBooks} 在客户端资源重载时读取。根对象只有两项：{@code title} 与
 * {@code pages}；每页至少有一个 {@code type}。</p>
 *
 * <p>{@code jump} 是目标页在 {@code pages} 数组里的下标，从 0 开始，不是“正文第几页”。
 * 这样改一本书的献词页数时，目录不必跟着改数字。</p>
 */
public class GPNovelBook {

    /** 没有主题色时保留原版狗书贴图的蓝色。 */
    public static final int NO_ACCENT = -1;

    private final ResourceLocation id;
    private final Component title;
    private final Component author;
    private final int accent;
    private final List<GPNovelPage> pages;
    private final List<Integer> chapterPages;
    private final int bodyStart;

    private GPNovelBook(ResourceLocation id, Component title, Component author,
                        int accent, List<GPNovelPage> pages) {
        this.id = id;
        this.title = title;
        this.author = author;
        this.accent = accent;
        this.pages = List.copyOf(pages);
        this.chapterPages = collectChapterPages(this.pages);
        this.bodyStart = leadingFrontMatter(this.pages);
    }

    @NotNull
    public static GPNovelBook parse(@NotNull JsonElement root, @NotNull ResourceLocation id) {
        if (!root.isJsonObject()) {
            throw new JsonParseException("novel book root must be an object");
        }
        JsonObject object = root.getAsJsonObject();

        Component title = object.has("title")
                ? GPNovelText.parse(object.get("title"), id + ".title")
                : Component.literal(id.toString());
        Component author = object.has("author")
                ? GPNovelText.parse(object.get("author"), id + ".author")
                : Component.empty();
        int accent = parseAccent(object.get("accent"), id + ".accent");

        JsonElement pagesElement = object.get("pages");
        if (pagesElement == null || !pagesElement.isJsonArray()) {
            throw new JsonParseException(id + " is missing a 'pages' array");
        }
        JsonArray array = pagesElement.getAsJsonArray();
        if (array.isEmpty()) {
            throw new JsonParseException(id + " has no pages");
        }

        List<GPNovelPage> pages = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            pages.add(parsePage(array.get(index), id + ".pages[" + index + "]"));
        }

        int pageCount = pages.size();
        for (int index = 0; index < pageCount; index++) {
            if (pages.get(index) instanceof GPNovelPage.Contents contents) {
                validateLinks(contents.links(), pageCount,
                        id + ".pages[" + index + "].links");
            }
        }

        return new GPNovelBook(id, title, author, accent, pages);
    }

    private static GPNovelPage parsePage(JsonElement element, String where) {
        if (!element.isJsonObject()) {
            throw new JsonParseException(where + " must be an object");
        }
        JsonObject object = element.getAsJsonObject();
        String type = pageType(object, where);

        return switch (type) {
            case "dedicate" -> new GPNovelPage.Dedicate(
                    parseImage(object.get("image"), where + ".image"),
                    GPNovelText.parse(object.get("dedication"), where + ".dedication"),
                    GPNovelText.parse(object.get("text"), where + ".text"));
            case "contents" -> new GPNovelPage.Contents(
                    GPNovelText.parse(object.get("title"), where + ".title"),
                    parseLinks(object.get("links"), where + ".links", 0));
            case "chapter" -> new GPNovelPage.Chapter(
                    GPNovelText.parse(firstPresent(object, "title", "chapter"),
                            where + ".title"),
                    GPNovelText.parse(object.get("text"), where + ".text"));
            case "text" -> new GPNovelPage.Text(
                    GPNovelText.parse(object.get("text"), where + ".text"));
            default -> throw new JsonParseException(where + " has unknown type '" + type + "'");
        };
    }

    private static String pageType(JsonObject object, String where) {
        JsonElement element = object.get("type");
        if (element == null || !element.isJsonPrimitive()) {
            throw new JsonParseException(where + " is missing a 'type'");
        }
        String type = element.getAsString();
        return switch (type) {
            case "novel_dedicate" -> "dedicate";
            case "novel_contents" -> "contents";
            case "novel_chapter" -> "chapter";
            case "novel_text" -> "text";
            default -> type;
        };
    }

    private static int parseAccent(@Nullable JsonElement element, String where) {
        if (element == null || element.isJsonNull()) {
            return NO_ACCENT;
        }
        if (!element.isJsonPrimitive()) {
            throw new JsonParseException(where + " must be a #RRGGBB string or an RGB number");
        }

        if (element.getAsJsonPrimitive().isNumber()) {
            int value = element.getAsInt();
            if (value < 0 || value > 0xFFFFFF) {
                throw new JsonParseException(where + " must be between 0x000000 and 0xFFFFFF");
            }
            return value;
        }

        String text = element.getAsString().trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        } else if (text.startsWith("0x") || text.startsWith("0X")) {
            text = text.substring(2);
        }
        if (text.length() != 6) {
            throw new JsonParseException(where + " must be a six-digit #RRGGBB color");
        }
        try {
            return Integer.parseInt(text, 16);
        } catch (NumberFormatException error) {
            throw new JsonParseException(where + " is not a valid hex color: " + element, error);
        }
    }

    @Nullable
    private static ResourceLocation parseImage(@Nullable JsonElement element, String where) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive()) {
            throw new JsonParseException(where + " must be a resource location string");
        }
        ResourceLocation image = ResourceLocation.tryParse(element.getAsString());
        if (image == null) {
            throw new JsonParseException(where + " is not a valid resource location: "
                    + element.getAsString());
        }
        return image;
    }

    @SuppressWarnings("SameParameterValue")
    private static @Nullable JsonElement firstPresent(JsonObject object, String first,
                                                      String second) {
        return object.has(first) ? object.get(first) : object.get(second);
    }

    private static List<GPNovelLink> parseLinks(@Nullable JsonElement element, String where,
                                                int depth) {
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        if (!element.isJsonArray()) {
            throw new JsonParseException(where + " must be an array");
        }
        JsonArray array = element.getAsJsonArray();
        List<GPNovelLink> links = new ArrayList<>(array.size());
        for (int index = 0; index < array.size(); index++) {
            String linkWhere = where + "[" + index + "]";
            JsonElement linkElement = array.get(index);
            if (!linkElement.isJsonObject()) {
                throw new JsonParseException(linkWhere + " must be an object");
            }
            JsonObject link = linkElement.getAsJsonObject();
            if (!link.has("text")) {
                throw new JsonParseException(linkWhere + " is missing 'text'");
            }
            JsonElement jump = link.get("jump");
            if (jump == null || !jump.isJsonPrimitive() || !jump.getAsJsonPrimitive().isNumber()) {
                throw new JsonParseException(linkWhere + " needs an integer 'jump'");
            }
            links.add(new GPNovelLink(
                    GPNovelText.parse(link.get("text"), linkWhere + ".text"),
                    jump.getAsInt(),
                    depth,
                    parseLinks(link.get("links"), linkWhere + ".links", depth + 1)));
        }
        return links;
    }

    private static void validateLinks(List<GPNovelLink> links, int pageCount, String where) {
        for (int index = 0; index < links.size(); index++) {
            GPNovelLink link = links.get(index);
            if (link.targetPage() < 0 || link.targetPage() >= pageCount) {
                throw new JsonParseException(where + "[" + index + "] jumps to page "
                        + link.targetPage() + ", but the book has " + pageCount + " pages");
            }
            validateLinks(link.children(), pageCount, where + "[" + index + "].links");
        }
    }

    private static List<Integer> collectChapterPages(List<GPNovelPage> pages) {
        List<Integer> chapters = new ArrayList<>();
        for (int index = 0; index < pages.size(); index++) {
            if (pages.get(index) instanceof GPNovelPage.Chapter) {
                chapters.add(index);
            }
        }
        return List.copyOf(chapters);
    }

    private static int leadingFrontMatter(List<GPNovelPage> pages) {
        int index = 0;
        while (index < pages.size()) {
            GPNovelPage page = pages.get(index);
            if (!(page instanceof GPNovelPage.Dedicate) && !(page instanceof GPNovelPage.Contents)) {
                break;
            }
            index++;
        }
        return index;
    }

    @NotNull
    public ResourceLocation id() {
        return id;
    }

    @NotNull
    public Component title() {
        return title;
    }

    @NotNull
    public Component author() {
        return author;
    }

    /** 主题色 {@code 0xRRGGBB}；{@link #NO_ACCENT} 表示保留原版蓝色。 */
    public int accent() {
        return accent;
    }

    @NotNull
    public List<GPNovelPage> pages() {
        return pages;
    }

    public int pageCount() {
        return pages.size();
    }

    @Nullable
    public GPNovelPage page(int index) {
        return index >= 0 && index < pages.size() ? pages.get(index) : null;
    }

    /** 所有章节页的下标，按出现顺序排列。 */
    @NotNull
    public List<Integer> chapterPages() {
        return chapterPages;
    }

    /** 正文开始的下标：前置献词页与目录页之后的第一页。 */
    public int bodyStart() {
        return bodyStart;
    }

    /**
     * 这一页在正文里显示的页码，从 1 开始；前置页返回 0。
     */
    public int printedPageNumber(int index) {
        if (index < bodyStart || index >= pages.size()) {
            return 0;
        }
        return index - bodyStart + 1;
    }

    public int firstChapterPage() {
        return chapterPages.isEmpty() ? -1 : chapterPages.getFirst();
    }

    public int firstContentsPage() {
        for (int index = 0; index < pages.size(); index++) {
            if (pages.get(index) instanceof GPNovelPage.Contents) {
                return index;
            }
        }
        return -1;
    }

    /** 从 {@code after} 之后开始找到的第一个章节页；没有时返回 -1。 */
    public int nextChapterPage(int after) {
        for (int page : chapterPages) {
            if (page > after) {
                return page;
            }
        }
        return -1;
    }

    /** {@code before} 之前最近的章节页；没有时返回 -1。 */
    public int previousChapterPage(int before) {
        int found = -1;
        for (int page : chapterPages) {
            if (page >= before) {
                break;
            }
            found = page;
        }
        return found;
    }

    /** 重载日志里的一行摘要。 */
    @NotNull
    public String describe() {
        return pages.size() + " pages, " + chapterPages.size() + " chapters, body starts at "
                + (bodyStart + 1);
    }
}
