package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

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
 * 我们自己的多方块结构格式，按玩家看待结构的方式描述：最底层在前，行从北到南，字符从西到东。
 *
 * <pre>
 * {
 *   "layers": [
 *     ["xxx", "xxx", "xxx"],        // 第 1 层，最底层
 *     ["xxx", "xox", "xax"],
 *     ["xxx", "xxx", "xxx"],
 *     ["xxo", "xxx", "oxx"]         // 第 4 层，最顶层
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
 *
 * <p>类本身不再标 {@code final}：它是下游会拿着到处传的结构模型，机器可以基于它派生
 * “程序化生成的结构”之类。构造函数仍是 {@code private}（所有实例都来自 {@link #parse}），
 * 要放开继承时把它改为 {@code protected} 即可，行为不变。</p>
 */
public class GPStructurePattern {

    /** 通配符：匹配任意方块，且不计入机壳数量。 */
    public static final char ANY = 'o';

    private final List<List<String>> layers;
    private final Map<Character, String> keys;
    /**
     * 按符号声明的方块状态文本，仅对声明了它的符号有值。
     *
     * <p>结构文件可以给某个符号附带一个方块状态串；第一阶段不使用它，
     * 只保留解析结果，供后续投影/一键建造读取。</p>
     */
    private final Map<Character, String> states;
    private final char wildcard;
    private final GPStructureMaster master;
    /**
     * 布局是否直接来自 NBT。
     *
     * <p>布局以“主机朝北”为规范帧：层自底向上、行自北向南，状态已经换算到该帧；
     * 列已经换算到匹配器的右手系，因此直接交给 {@link GPStructureOrientation#cell}
     * 就能还原规范帧的形状。预览再把整机绕 Y 轴转 180°，让机器正面朝向镜头。</p>
     */
    private final boolean nbtDirect;

    private GPStructurePattern(List<List<String>> layers,
                             Map<Character, String> keys,
                             Map<Character, String> states,
                             char wildcard,
                             GPStructureMaster master,
                             boolean nbtDirect) {
        this.layers = layers;
        this.keys = keys;
        this.states = states;
        this.wildcard = wildcard;
        this.master = master;
        this.nbtDirect = nbtDirect;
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

    public GPStructureMaster master() {
        return master;
    }

    public boolean nbtDirect() {
        return nbtDirect;
    }

    /** 指定格子的符号，按我们自己的坐标：列、层（自底向上）、行。 */
    public char symbolAt(int column, int layer, int row) {
        return layers.get(layer).get(row).charAt(column);
    }

    /** 给定符号是否是“什么都匹配、什么都不检查”的通配符。 */
    public boolean isWildcard(char symbol) {
        return symbol == wildcard;
    }

    /**
     * 把符号解析成它所代表的方块或标签；通配符返回 {@code null}。
     *
     * <p>返回的是结构文件里的原始字符串，由调用方判断它是方块 id 还是 {@code #tag}。</p>
     */
    @Nullable
    public String keyAt(char symbol) {
        return keys.get(symbol);
    }

    /** 结构中所有不同的非通配符符号。 */
    public Set<Character> symbols() {
        return keys.keySet();
    }

    /**
     * 符号声明的方块状态串；未声明时返回 {@code null}。
     *
     * <p>写成原版的 {@code minecraft:block[prop=value,...]} 形式，建造器可以直接交给状态解析器。
     * 这里只会出现模型自己的 {@code facing}、{@code half} 与连接类属性；结构没有钉死的部分保持
     * 方块的默认值。</p>
     */
    @Nullable
    public String stateAt(char symbol) {
        return states.get(symbol);
    }

    public static GPStructurePattern parse(JsonElement root) {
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

        return new GPStructurePattern(layers, keys, states, wildcard, locate(layers, masterSymbol),
                object.has("nbt_direct") && object.get("nbt_direct").getAsBoolean());
    }

    private static char singleCharacter(String value, String field) {
        if (value.length() != 1) {
            throw new JsonParseException(field + " must be a single character, got '" + value + "'");
        }
        return value.charAt(0);
    }

    private static GPStructureMaster locate(List<List<String>> layers, char symbol) {
        GPStructureMaster found = null;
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
                found = new GPStructureMaster(column, layer, row);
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
     * key 上可选的 {@code state} 文本；未声明时返回 {@code null}。
     *
     * <p>这里不做校验：解析它需要 {@code HolderLookup}，而数据重载不会把它交给我们，所以改由建造器
     * 解析并汇报。这样一处笔误只损失一次放置，而不是整份结构被丢弃。</p>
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

    /** 描述已解析的结构；供重载日志那一行使用。 */
    public String describe() {
        return width() + "x" + depth() + "x" + height()
                + " (w x d x h), master at column " + (master.column() + 1)
                + ", layer " + (master.layer() + 1) + ", row " + (master.row() + 1);
    }
}
