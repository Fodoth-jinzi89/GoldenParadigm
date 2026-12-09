package net.fodoth.skina.goldenparadigm.multiblock.port.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 解析端口的频道字段。
 *
 * <p>该字段保存以逗号分隔的整数列表，例如 {@code 0}、{@code 1}、{@code 0,1} 或 {@code -3,4,5}。
 * 解析不出非空列表时一律收敛为 {@code "0"}，而 {@code 0} 是通配符：包含它的字段只保留这一个值，
 * 因为“所有频道”和“频道 0 与 3”含义相同，后者只是更令人困惑的说法。</p>
 *
 * <p>解析是文本的纯函数，因此方块实体、机器和界面无需再存一份副本，就能对某个字段的含义达成一致。</p>
 */
public final class GPPortChannels {

    /** 通配频道：携带它的端口加入所有分组。 */
    public static final int WILDCARD = 0;

    /** 通配端口的规范文本，也是任何无法解析时的回退值。 */
    public static final String WILDCARD_TEXT = "0";

    private GPPortChannels() {
    }

    /**
     * 规范化字段文本。
     *
     * <p>返回真正应当存下来的文本：能解析时返回原文，不能解析时返回 {@link #WILDCARD_TEXT}。
     * 指明通配符的字段会收敛为它本身，因为在它旁边列出其他频道不改变任何结果。</p>
     */
    public static String normalise(String raw) {
        List<Integer> channels = parse(raw);
        if (channels.isEmpty()) {
            return WILDCARD_TEXT;
        }
        if (channels.contains(WILDCARD)) {
            return WILDCARD_TEXT;
        }
        StringBuilder out = new StringBuilder();
        for (int index = 0; index < channels.size(); index++) {
            if (index > 0) {
                out.append(',');
            }
            out.append(channels.get(index));
        }
        return out.toString();
    }

    /**
     * 字段文本所指的频道，已去重，并保持书写顺序。
     *
     * <p>结果为空表示文本无法解析——调用方将其视为通配符而非“没有频道”，这样损坏的字段永远不会
     * 让端口悄悄地被排除在所有分组之外。</p>
     */
    public static List<Integer> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<Integer> out = new ArrayList<>();
        for (String part : raw.split(",", -1)) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                // 空段是格式错误的列表，而不是缺失的条目："1,,2" 是笔误，
                // 把它当成 "1,2" 会让玩家看不到这个错误。
                return List.of();
            }
            int value;
            try {
                value = Integer.parseInt(trimmed);
            } catch (NumberFormatException rejected) {
                return List.of();
            }
            if (!out.contains(value)) {
                out.add(value);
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
}
