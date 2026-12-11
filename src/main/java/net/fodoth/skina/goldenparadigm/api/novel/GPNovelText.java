package net.fodoth.skina.goldenparadigm.api.novel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 小说书 JSON 里的文本字段。
 *
 * <p>支持三种写法：普通字符串按字面量处理；{@code {"text": "..."}} 是字面量；
 * {@code {"translate": "key", "with": [...]}} 是本地化键。数组会按顺序拼成一个组件。
 * 章节正文里可以直接写 {@code §} 格式码，原版字体仍会解析它们。</p>
 */
public final class GPNovelText {

    private GPNovelText() {
    }

    @NotNull
    public static Component parse(@Nullable JsonElement element, @NotNull String where) {
        if (element == null || element.isJsonNull()) {
            return Component.empty();
        }
        if (element.isJsonPrimitive()) {
            return Component.literal(element.getAsString());
        }
        if (element.isJsonArray()) {
            MutableComponent result = Component.empty();
            JsonArray array = element.getAsJsonArray();
            for (int index = 0; index < array.size(); index++) {
                result.append(parse(array.get(index), where + "[" + index + "]"));
            }
            return result;
        }
        if (!element.isJsonObject()) {
            throw new JsonParseException(where + " must be a string, array or text component object");
        }

        JsonObject object = element.getAsJsonObject();
        if (object.has("text")) {
            return Component.literal(object.get("text").getAsString());
        }
        if (object.has("translate")) {
            return Component.translatable(object.get("translate").getAsString(), arguments(object, where));
        }
        throw new JsonParseException(where + " needs either a 'text' or a 'translate' field");
    }

    private static Object[] arguments(JsonObject object, String where) {
        JsonElement with = object.get("with");
        if (with == null || !with.isJsonArray()) {
            return new Object[0];
        }
        JsonArray array = with.getAsJsonArray();
        Object[] arguments = new Object[array.size()];
        for (int index = 0; index < array.size(); index++) {
            arguments[index] = parse(array.get(index), where + ".with[" + index + "]");
        }
        return arguments;
    }
}
