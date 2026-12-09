package net.fodoth.skina.goldenparadigm.multiblock.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import com.google.gson.JsonParseException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Our own multiblock structure format, described the way a player sees the structure:
 * bottom layer first, rows north to south, characters west to east.
 *
 * <pre>
 * {
 *   "layers": [
 *     ["xxx", "xxx", "xxx"],        // layer 1, the bottom one
 *     ["xxx", "xox", "xax"],
 *     ["xxx", "xxx", "xxx"],
 *     ["xxo", "xxx", "oxx"]         // layer 4, the top one
 *   ],
 *   "keys": {
 *     "a": { "block": "goldenparadigm:chemical_plant_controller" },
 *     "x": "#goldenparadigm:multiblock/ports"
 *   },
 *   "master": "a",
 *   "any": "o"
 * }
 * </pre>
 *
 * <p>层自底向上、每层由北向南、每行由西向东，与玩家在结构文件里读到的顺序一致；
 * 匹配时只按主机自己的朝向展开一次，不做二十四朝向搜索。</p>
 */
public final class MultiblockPattern {

    /** 通配符：匹配任意方块，且不计入机壳数量。 */
    public static final char ANY = 'o';

    /** A master cell in our own coordinates: column west-east, layer bottom-up, row north-south. */
    public record Master(int column, int layer, int row) {
    }

    private final List<List<String>> layers;
    private final Map<Character, String> keys;
    /**
     * Per-symbol blockstate text, for symbols that name one.
     *
     * <p>结构文件可以给某个符号附带一个方块状态串；第一阶段不使用它，
     * 只保留解析结果，供后续投影/一键建造读取。</p>
     */
    private final Map<Character, String> states;
    private final char wildcard;
    private final Master master;

    private MultiblockPattern(List<List<String>> layers,
                                Map<Character, String> keys,
                                Map<Character, String> states,
                                char wildcard,
                                Master master) {
        this.layers = layers;
        this.keys = keys;
        this.states = states;
        this.wildcard = wildcard;
        this.master = master;
    }

    public int width() {
        return layers.getFirst().getFirst().length();
    }

    public int depth() {
        return layers.getFirst().size();
    }

    public int height() {
        return layers.size();
    }

    public Master master() {
        return master;
    }

    /** Symbol at the given cell, in our own coordinates: column, layer (bottom-up), row. */
    public char symbolAt(int column, int layer, int row) {
        return layers.get(layer).get(row).charAt(column);
    }

    /** Whether the given symbol is the "match anything, check nothing" wildcard. */
    public boolean isWildcard(char symbol) {
        return symbol == wildcard;
    }

    /**
     * Resolves a symbol to the block or tag it stands for, or {@code null} for the wildcard.
     *
     * <p>Returned as the raw string from the structure file, so the caller decides whether it is
     * a block id or a {@code #tag}.</p>
     */
    @Nullable
    public String keyAt(char symbol) {
        return keys.get(symbol);
    }

    /** Every distinct non-wildcard symbol in the structure. */
    public Set<Character> symbols() {
        return keys.keySet();
    }

    /**
     * The blockstate text declared for a symbol, or {@code null} when it names none.
     *
     * <p>Written in vanilla's {@code minecraft:block[prop=value,...]} form, so the builder can hand
     * it straight to the state parser. Only the model's own {@code facing}, {@code half} and
     * connection properties are ever put here; anything the structure does not pin down keeps the
     * block's default.</p>
     */
    @Nullable
    public String stateAt(char symbol) {
        return states.get(symbol);
    }

    public static MultiblockPattern parse(JsonElement root) {
        if (root == null || !root.isJsonObject()) {
            throw new JsonParseException("structure root must be an object");
        }
        JsonObject object = root.getAsJsonObject();

        char wildcard = 'o';
        if (object.has("any")) {
            wildcard = singleCharacter(object.get("any").getAsString(), "'any'");
        }

        Map<Character, String> states = new LinkedHashMap<>();
        Map<Character, String> keys = parseKeys(object, states);
        List<List<String>> layers = parseLayers(object, keys, wildcard);

        JsonElement masterElement = object.get("master");
        if (masterElement == null) {
            throw new JsonParseException("missing 'master' character");
        }
        char masterSymbol = singleCharacter(masterElement.getAsString(), "'master'");
        if (!keys.containsKey(masterSymbol)) {
            throw new JsonParseException(
                    "'master' symbol '" + masterSymbol + "' is not declared in 'keys'");
        }

        return new MultiblockPattern(layers, keys, states, wildcard, locate(layers, masterSymbol));
    }

    private static char singleCharacter(String value, String field) {
        if (value.length() != 1) {
            throw new JsonParseException(field + " must be a single character, got '" + value + "'");
        }
        return value.charAt(0);
    }

    private static Master locate(List<List<String>> layers, char symbol) {
        Master found = null;
        for (int layer = 0; layer < layers.size(); layer++) {
            List<String> rows = layers.get(layer);
            for (int row = 0; row < rows.size(); row++) {
                int column = rows.get(row).indexOf(symbol);
                if (column < 0) {
                    continue;
                }
                if (found != null) {
                    throw new JsonParseException(
                            "the master block appears more than once; layer " + (layer + 1)
                                    + " row " + (row + 1) + " duplicates the earlier cell");
                }
                found = new Master(column, layer, row);
            }
        }
        if (found == null) {
            throw new JsonParseException("the master block '" + symbol + "' is not in any layer");
        }
        return found;
    }

    private static Map<Character, String> parseKeys(JsonObject object,
                                                    Map<Character, String> states) {
        JsonElement element = object.get("keys");
        if (element == null || !element.isJsonObject()) {
            throw new JsonParseException("missing 'keys' object");
        }

        Map<Character, String> keys = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            char symbol = singleCharacter(entry.getKey(), "key");
            if (symbol == ANY || symbol == ' ') {
                throw new JsonParseException("key '" + entry.getKey() + "' is reserved");
            }
            keys.put(symbol, parseKeyValue(entry.getValue(), entry.getKey()));
            String state = parseKeyState(entry.getValue());
            if (state != null) {
                states.put(symbol, state);
            }
        }
        return keys;
    }

    /**
     * The optional {@code state} text on a key, or {@code null} when it declares none.
     *
     * <p>Left unvalidated here: parsing it needs a {@code HolderLookup}, which a data reload does not
     * hand us, so the builder resolves and reports it instead. A typo then costs one placement
     * rather than discarding the whole structure.</p>
     */
    @Nullable
    private static String parseKeyState(JsonElement element) {
        if (!element.isJsonObject()) {
            return null;
        }
        JsonElement state = element.getAsJsonObject().get("state");
        return state == null || !state.isJsonPrimitive() ? null : state.getAsString();
    }

    /**
     * 把 key 缩减为方块 id 或 {@code #tag}，并在解析阶段校验语法，
     * 让拼写错误直接指向结构文件，而不是稍后变成一个静默不匹配。
     */
    private static String parseKeyValue(JsonElement element, String name) {
        if (!element.isJsonPrimitive()) {
            if (element.isJsonObject()) {
                JsonElement block = element.getAsJsonObject().get("block");
                if (block == null) {
                    throw new JsonParseException("key '" + name + "' needs a 'block' field");
                }
                return validate(block.getAsString(), name);
            }
            throw new JsonParseException("key '" + name + "' must be a block id, #tag or object");
        }
        return validate(element.getAsString(), name);
    }

    private static String validate(String id, String name) {
        if (id.startsWith("#")) {
            ResourceLocation location = ResourceLocation.tryParse(id.substring(1));
            if (location == null) {
                throw new JsonParseException("key '" + name + "' has an invalid tag '" + id + "'");
            }
            // 标签成员在匹配时再查；这里只验证 id 语法，结构可以引用尚未安装的模组方块。
            return id;
        }

        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) {
            throw new JsonParseException("key '" + name + "' has an invalid block id '" + id + "'");
        }
        return location.toString();
    }

    private static List<List<String>> parseLayers(JsonObject object,
                                                  Map<Character, String> keys,
                                                  char wildcard) {
        JsonElement element = object.get("layers");
        if (element == null || !element.isJsonArray()) {
            throw new JsonParseException("missing 'layers' array");
        }

        JsonArray layerArray = element.getAsJsonArray();
        if (layerArray.isEmpty()) {
            throw new JsonParseException("'layers' must not be empty");
        }

        List<List<String>> layers = new ArrayList<>(layerArray.size());
        int depth = -1;
        int width = -1;

        for (int index = 0; index < layerArray.size(); index++) {
            JsonElement layerElement = layerArray.get(index);
            List<String> rows = getRows(layerElement, index);

            if (depth < 0) {
                depth = rows.size();
                width = rows.getFirst().length();
            }
            if (rows.size() != depth) {
                throw new JsonParseException(
                        "layer " + (index + 1) + " has " + rows.size() + " rows, expected " + depth);
            }
            for (int row = 0; row < rows.size(); row++) {
                if (rows.get(row).length() != width) {
                    throw new JsonParseException(
                            "layer " + (index + 1) + " row " + (row + 1) + " is "
                                    + rows.get(row).length() + " wide, expected " + width);
                }
            }
            layers.add(rows);
        }

        for (int layer = 0; layer < layers.size(); layer++) {
            List<String> rows = layers.get(layer);
            for (int row = 0; row < rows.size(); row++) {
                String line = rows.get(row);
                for (int column = 0; column < line.length(); column++) {
                    char symbol = line.charAt(column);
                    if (symbol != wildcard && !keys.containsKey(symbol)) {
                        throw new JsonParseException(
                                "layer " + (layer + 1) + " row " + (row + 1)
                                        + " column " + (column + 1) + " uses '" + symbol
                                        + "', which is not declared in 'keys'");
                    }
                }
            }
        }
        return layers;
    }

    private static @NotNull List<String> getRows(JsonElement layerElement, int index) {
        if (!layerElement.isJsonArray()) {
            throw new JsonParseException("layer " + (index + 1) + " must be an array of rows");
        }
        JsonArray rowArray = layerElement.getAsJsonArray();
        if (rowArray.isEmpty()) {
            throw new JsonParseException("layer " + (index + 1) + " must not be empty");
        }

        List<String> rows = new ArrayList<>(rowArray.size());
        for (JsonElement rowElement : rowArray) {
            String row = rowElement.getAsString();
            if (row.isEmpty()) {
                throw new JsonParseException("layer " + (index + 1) + " contains an empty row");
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 某个方块状态是否满足这个符号对应的 key。
     *
     * <p>key 是 {@code #tag} 时按标签判定，否则按方块 id 判定。通配符永远满足。</p>
     */
    public boolean matches(char symbol, BlockState state) {
        if (isWildcard(symbol)) {
            return true;
        }
        String key = keyAt(symbol);
        if (key == null) {
            return false;
        }
        if (key.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(key.substring(1));
            return tagId != null && state.is(TagKey.create(Registries.BLOCK, tagId));
        }
        ResourceLocation blockId = ResourceLocation.tryParse(key);
        return blockId != null
                && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(blockId);
    }

    /** Describes the parsed structure; used for the reload log line. */
    public String describe() {
        return width() + "x" + depth() + "x" + height()
                + " (w x d x h), master at column " + (master.column() + 1)
                + ", layer " + (master.layer() + 1) + ", row " + (master.row() + 1);
    }
}
