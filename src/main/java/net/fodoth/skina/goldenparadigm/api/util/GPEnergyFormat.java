package net.fodoth.skina.goldenparadigm.api.util;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * 按 {@code avaritia_more_items} 的方式格式化能量数值。
 *
 * <p>单位阶梯是原实现自己的——{@code "", k, M, G, T, P, E, Z, Y}，每级一千——小数部分最多保留
 * 两位并去掉末尾的零。与原实现保持一致很重要，因为它的机器就挨着我们的：同一个数字不该在两个相邻的
 * GUI 里读出不同结果。</p>
 *
 * <p>原实现的 {@code FluxAmountFormat} 基于十进制字符串、这里无法复用：它是绑在 AE2 的
 * {@code BigBytes} 上的兼容类，而且截断而非四舍五入。本实现接收普通 {@code long} 并做舍入，
 * 这让单位区间顶端的最后一位显示依然诚实。</p>
 */
@SuppressWarnings("unused")
public final class GPEnergyFormat {

    private static final String[] UNITS = {"", "k", "M", "G", "T", "P", "E", "Z", "Y"};

    /**
     * 超过 {@code Y} 之后阶梯不再给单位命名，于是千的数量变成指数：{@code 1.2e30}。
     * 过了 10^27，这是不发明新字母的诚实写法。
     */
    private static final String EXPONENT_MARK = "e";

    /** 保留的小数位数，与原实现一致。 */
    private static final int SCALE = 2;

    private GPEnergyFormat() {
    }

    /**
     * 连单位一起格式化，例如 {@code 106}、{@code 1.06 k}、{@code 1.6 M}。
     *
     * <p>数字与单位之间隔一个空格，于是 {@code "1.06 k"} 读起来是一个值，而不是一个数字粘着一个字母。</p>
     */
    public static String format(long amount) {
        return format(BigInteger.valueOf(amount), true);
    }

    /** 不带单位地格式化，供自己附加单位（例如能量后缀）的调用方使用。 */
    public static String formatNumber(long amount) {
        return format(BigInteger.valueOf(amount), false);
    }

    /**
     * 把每一位都写出来，按玩家语言的数字分组方式分节。
     *
     * <p>上面的紧凑形式适合机器自己的 GUI，那里数字不停变化、空间紧张。配方页只读一次，且必须精确
     * 说明成本，所以改用这个形式——{@code 5.6 M} 会让玩家自己猜。</p>
     *
     * <p>分组分隔符取自客户端 locale 而不是固定为逗号：英文与中文都用逗号，但决定权在 locale，
     * 这样任何游戏语言下都正确。</p>
     */
    public static String formatExpanded(long amount) {
        DecimalFormat format = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.getDefault()));
        format.setRoundingMode(RoundingMode.DOWN);
        return format.format(amount);
    }

    /**
     * 格式化数量并粘上单位，用数字本身所暗示的分隔方式。
     *
     * <p>紧凑数字自带前缀——{@code 1.06k}——所以单位直接跟在后面，整体读成一个记号
     * {@code 1.06kFE/t}。裸数字没有可依附的东西，于是保留一个空格：{@code 64 FE/t}。在这里做而不是
     * 交给翻译，各个窗口的拼法才会一致。</p>
     */
    public static String formatWithUnit(long amount, String unit) {
        return formatWithUnit(BigInteger.valueOf(amount), unit);
    }

    /** 不带单位的紧凑数字，适用于任意量级。 */
    public static String formatNumber(BigInteger amount) {
        return format(amount, false);
    }

    /** 同上，适用于任意量级。 */
    public static String formatWithUnit(BigInteger amount, String unit) {
        String figure = format(amount);
        if (unit.isEmpty()) {
            return figure;
        }
        // 前缀是区分两种情形的依据：带前缀的数字与单位构成一个记号，普通数字则是数字后跟单位。
        boolean compact = figure.length() > format(amount, false).length();
        return compact ? figure + unit : figure + " " + unit;
    }

    /**
     * 带单位的展开数字：{@code 1,728 FE}。
     *
     * <p>总是带空格。展开的数字没有紧凑前缀，单位便无物可依附——这与裸 {@code 64} 加空格、
     * {@code 1.06 k} 不加空格是同一个道理。</p>
     */
    public static String formatExpandedWithUnit(long amount, String unit) {
        String figure = formatExpanded(amount);
        return unit.isEmpty() ? figure : figure + " " + unit;
    }

    /** 紧凑形式，适用于任意量级。 */
    public static String format(BigInteger amount) {
        return format(amount, true);
    }

    private static String format(BigInteger amount, boolean withUnit) {
        boolean negative = amount.signum() < 0;
        BigDecimal value = new BigDecimal(amount.abs());

        int unit = 0;
        while (unit < UNITS.length - 1 && value.compareTo(THOUSAND) >= 0) {
            value = value.movePointLeft(3);
            unit++;
        }

        // 舍入（而非截断）让 999.999 k 不会显示成 "999.99 k"，而下一步本该是 1 M；
        // 进位可能把值推到下一个单位。
        value = value.setScale(SCALE, RoundingMode.HALF_UP);
        if (value.compareTo(THOUSAND) >= 0 && unit < UNITS.length - 1) {
            value = value.movePointLeft(3);
            unit++;
        }
        value = value.stripTrailingZeros();

        String number = value.toPlainString();
        if (negative) {
            number = "-" + number;
        }
        if (!withUnit) {
            return number;
        }
        if (unit > 0) {
            return number + " " + UNITS[unit];
        }
        // 越过最后一个命名单位后，继续相除并改为报告指数。
        int thousands = 0;
        while (value.compareTo(THOUSAND) >= 0) {
            value = value.movePointLeft(3);
            thousands++;
        }
        if (thousands == 0) {
            return number;
        }
        return value.stripTrailingZeros().toPlainString() + EXPONENT_MARK + (thousands * 3);
    }

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
}
