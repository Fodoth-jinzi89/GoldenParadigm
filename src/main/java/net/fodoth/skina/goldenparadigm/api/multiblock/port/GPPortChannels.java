package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析端口的频道与模式字段。
 *
 * <p>该字段保存以逗号分隔的整数或闭区间，例如 {@code 0}、{@code 1}、{@code 0,1}、
 * {@code 1-5} 或 {@code -5,1-4,9}；中文逗号按英文逗号接受。解析不出非空列表时一律收敛为
 * {@code "0"}，而 {@code 0} 是通配符：包含它的字段只保留这一个值，因为“所有频道”和
 * “频道 0 与 3”含义相同，后者只是更令人困惑的说法。</p>
 *
 * <p>规范化会把区间展开后按数值合并，升序排列并把相邻值压成区间：{@code 1,3,9,-5,2-4}
 * 保存为 {@code -5,1-4,9}，而 {@code 0,1-5} 保存为 {@code 0}。</p>
 *
 * <p>解析是文本的纯函数，因此方块实体、机器和界面无需再存一份副本，就能对某个字段的含义达成一致。</p>
 */
public final class GPPortChannels {

    /** 通配频道：携带它的端口加入所有分组。 */
    public static final int WILDCARD = 0;

    /** 通配端口的规范文本，也是任何无法解析时的回退值。 */
    public static final String WILDCARD_TEXT = "0";

    /**
     * 单次解析最多展开多少个整数。
     *
     * <p>64 字符的字段可以写出覆盖整个 {@code int} 的区间；若真的逐个展开，会让主机和界面
     * 吞掉巨量内存。超出的输入按格式错误处理，回退为通配符。</p>
     */
    private static final int MAX_VALUES = 4096;

    private static final Pattern SINGLE = Pattern.compile("^[+-]?\\d+$");
    private static final Pattern RANGE = Pattern.compile("^([+-]?\\d+)\\s*-\\s*([+-]?\\d+)$");

    private record Range(int start, int end) {
        boolean contains(@SuppressWarnings("SameParameterValue") int value) {
            return value >= this.start && value <= this.end;
        }
    }

    private GPPortChannels() {
    }

    /**
     * 规范化字段文本。
     *
     * <p>返回真正应当存下来的文本：格式错误时返回 {@link #WILDCARD_TEXT}。区间展开、去重、
     * 升序排列并合并相邻值；指明通配符的字段会收敛为它本身，因为在它旁边列出其他频道不改变任何结果。</p>
     */
    public static String normalise(String raw) {
        List<Range> ranges = parseRanges(raw);
        if (ranges == null) {
            return WILDCARD_TEXT;
        }
        for (Range range : ranges) {
            if (range.contains(WILDCARD)) {
                return WILDCARD_TEXT;
            }
        }
        StringBuilder out = new StringBuilder();
        for (int index = 0; index < ranges.size(); index++) {
            if (index > 0) {
                out.append(',');
            }
            Range range = ranges.get(index);
            out.append(range.start());
            if (range.start() != range.end()) {
                out.append('-').append(range.end());
            }
        }
        return out.toString();
    }

    /**
     * 字段文本所指的频道，已展开、去重并升序排列。
     *
     * <p>结果为空表示文本无法解析——调用方将其视为通配符而非“没有频道”，这样损坏的字段永远不会
     * 让端口悄悄地被排除在所有分组之外。</p>
     */
    public static List<Integer> parse(String raw) {
        List<Range> ranges = parseRanges(raw);
        if (ranges == null) {
            return List.of();
        }
        List<Integer> out = new ArrayList<>();
        for (Range range : ranges) {
            for (long value = range.start(); value <= range.end(); value++) {
                out.add((int) value);
            }
        }
        return out;
    }

    /** 文本表示“所有频道”时为 true。 */
    public static boolean isWildcard(String raw) {
        return parse(raw).contains(WILDCARD);
    }

    /**
     * 端口真正应答的频道。
     *
     * <p>通配端口应答所有分组；否则使用解析出的列表，而无法解析的文本同样视为通配符。</p>
     */
    public static List<Integer> effective(String raw) {
        List<Integer> parsed = parse(raw);
        if (parsed.isEmpty()) {
            return List.of(WILDCARD);
        }
        return parsed;
    }

    /** 位于这些频道上的端口是否参与 {@code channel} 对应的分组。 */
    public static boolean joins(@Nullable String raw, int channel) {
        List<Integer> parsed = effective(raw);
        return parsed.contains(WILDCARD) || parsed.contains(channel);
    }

    @Nullable
    private static List<Range> parseRanges(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.replace('，', ',').strip();
        if (text.isEmpty()) {
            return null;
        }
        String[] parts = text.split(",", -1);
        List<Range> ranges = new ArrayList<>(parts.length);
        for (String part : parts) {
            Range range = parseRange(part.strip());
            if (range == null) {
                // 空段是格式错误的列表，而不是缺失的条目："1,,2" 是笔误，
                // 把它当成 "1,2" 会让玩家看不到这个错误。
                return null;
            }
            ranges.add(range);
        }
        ranges.sort(Comparator.comparingInt(Range::start).thenComparingInt(Range::end));
        List<Range> merged = createMerged(ranges);
        long total = 0L;
        for (Range range : merged) {
            total += (long) range.end() - range.start() + 1L;
            if (total > MAX_VALUES) {
                return null;
            }
        }
        return merged;
    }

    private static @NotNull List<Range> createMerged(List<Range> ranges) {
        List<Range> merged = new ArrayList<>(ranges.size());
        for (Range range : ranges) {
            if (merged.isEmpty()) {
                merged.add(range);
                continue;
            }
            Range last = merged.getLast();
            if ((long) range.start() <= (long) last.end() + 1L) {
                if (range.end() > last.end()) {
                    merged.set(merged.size() - 1, new Range(last.start(), range.end()));
                }
            } else {
                merged.add(range);
            }
        }
        return merged;
    }

    @Nullable
    private static Range parseRange(String part) {
        if (part.isEmpty()) {
            return null;
        }
        if (SINGLE.matcher(part).matches()) {
            Integer value = parseInt(part);
            return value == null ? null : new Range(value, value);
        }
        Matcher matcher = RANGE.matcher(part);
        if (!matcher.matches()) {
            return null;
        }
        Integer start = parseInt(matcher.group(1));
        Integer end = parseInt(matcher.group(2));
        if (start == null || end == null || start > end) {
            return null;
        }
        return new Range(start, end);
    }

    @Nullable
    private static Integer parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException rejected) {
            return null;
        }
    }
}
