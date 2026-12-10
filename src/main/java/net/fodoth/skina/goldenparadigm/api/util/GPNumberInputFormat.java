package net.fodoth.skina.goldenparadigm.api.util;

import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * 读写各窗口里的整数输入框。
 *
 * <p>玩家按自己心里的量输入——{@code 1600}、{@code 1.6k}、{@code 16M}、{@code 1600G}——输入框则把
 * 存着的值以普通整数回显，并按客户端千位分隔符分组。两半共用一个工具，它们对后缀含义的理解才不会分家。</p>
 */
public final class GPNumberInputFormat {

    /**
     * 后缀，每级一千，与能量数字保持一致，同一个数字在模组各处读起来才会一样。用小写，
     * 因为那是原实现的写法；匹配不区分大小写，所以大写 {@code K} 也接受。
     */
    private static final String UNITS = "kmgtpezy";

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private GPNumberInputFormat() {
    }

    /** 存值的分组形式，例如 {@code 1,600}。 */
    public static String group(long value) {
        DecimalFormat format = new DecimalFormat("#,##0",
                DecimalFormatSymbols.getInstance(Locale.getDefault()));
        format.setRoundingMode(RoundingMode.DOWN);
        return format.format(value);
    }

    /**
     * 输入框里的文字所表示的数值，夹紧到 {@code int} 范围内。
     *
     * <p>先丢掉分组分隔符，这样从已经分组的框里读回来的文本还能再解析。末尾后缀按其千位步长相乘；
     * 小数部分截断，因为精确到达不了的量不该向上取整、越过玩家输入的数字。</p>
     *
     * @return 该值；文本根本不是数字时返回 {@code null}
     */
    @Nullable
    public static Integer parseInt(String raw) {
        BigDecimal value = parseDecimal(raw);
        if (value == null) {
            return null;
        }
        BigDecimal truncated = value.setScale(0, RoundingMode.DOWN);
        if (truncated.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            return Integer.MAX_VALUE;
        }
        if (truncated.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) < 0) {
            return Integer.MIN_VALUE;
        }
        return truncated.intValue();
    }

    /** 输入框里的文字所表示的精确值；它不是数字时返回 {@code null}。 */
    @Nullable
    public static BigDecimal parseDecimal(String raw) {
        if (raw == null) {
            return null;
        }
        String text = stripGrouping(raw.trim());
        if (text.isEmpty()) {
            return null;
        }

        int steps = 0;
        char last = text.charAt(text.length() - 1);
        if (Character.isLetter(last)) {
            int unit = UNITS.indexOf(Character.toLowerCase(last));
            if (unit < 0) {
                return null;
            }
            // 阶梯从千起算，所以第一个字母是一步，而不是零步。
            steps = unit + 1;
            text = text.substring(0, text.length() - 1);
        }
        if (text.isEmpty()) {
            return null;
        }

        BigDecimal value;
        try {
            value = new BigDecimal(text);
        } catch (NumberFormatException rejected) {
            return null;
        }
        return steps == 0 ? value : value.multiply(THOUSAND.pow(steps));
    }

    /**
     * 去掉分组数字携带的分隔符。
     *
     * <p>普通逗号与 locale 自己的分隔符都会被删掉：输入框写的是 locale 形式，但习惯了另一种写法的玩家
     * 不该因此被拒绝。</p>
     */
    private static String stripGrouping(String text) {
        char separator = DecimalFormatSymbols.getInstance(Locale.getDefault()).getGroupingSeparator();
        StringBuilder out = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == ',' || character == separator || Character.isWhitespace(character)) {
                continue;
            }
            out.append(character);
        }
        return out.toString();
    }
}
