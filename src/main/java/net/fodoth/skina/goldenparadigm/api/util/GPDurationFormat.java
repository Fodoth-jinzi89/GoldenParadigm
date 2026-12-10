package net.fodoth.skina.goldenparadigm.api.util;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * 把 tick 数格式化成人可读的时长。
 *
 * <p>阶梯固定为每秒 20 tick、每分 60 秒、每时 60 分、每天 24 小时；超过一天不再表示，所以很长的
 * 反应会读成一大串天数，而不是凭空造出月或年。</p>
 *
 * <p>从所选刻度直到最小单位都会打印出来，包括零，于是 {@code 1 分 0 秒} 仍能被认出是一分钟的配方，
 * 而不是塌缩成 {@code 1 分}。取整只在整个值上做一次，所以配方绝不会读成 {@code 1 分 60 秒}：
 * 进位在拆分单位之前就已应用。</p>
 *
 * <p>单位名称与每种组合的形状都是翻译键，从不是字面量，文本因此跟随玩家自己的语言。译者可以在
 * 模式内重排单位顺序（并舍弃不需要的单位），而不必改动代码。</p>
 */
public final class GPDurationFormat {

    public static final int TICKS_PER_SECOND = 20;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int MINUTES_PER_HOUR = 60;
    private static final int HOURS_PER_DAY = 24;

    private static final String KEY_TICKS = "goldenparadigm.duration.ticks";
    private static final String KEY_SECONDS_DECIMAL = "goldenparadigm.duration.seconds_decimal";
    private static final String KEY_MINUTES_SECONDS = "goldenparadigm.duration.minutes_seconds";
    private static final String KEY_HOURS = "goldenparadigm.duration.hours";
    private static final String KEY_DAYS = "goldenparadigm.duration.days";

    private GPDurationFormat() {
    }

    /**
     * 把时长格式化为本地化 component。
     *
     * <p>不足一秒时仍以 tick 表示：零点几个 tick 对玩家没有意义。从一秒起，形状随量级变化，
     * 正如规格所描述，所以这些分支是刻意的，而不是一个通用格式化器。</p>
     */
    public static Component format(int ticks) {
        if (ticks < TICKS_PER_SECOND) {
            return Component.translatable(KEY_TICKS, ticks);
        }

        double seconds = ticks / (double) TICKS_PER_SECOND;
        if (seconds < SECONDS_PER_MINUTE) {
            // 一位小数形式有自己独立的键：有些语言不用小数点，
            // 有些则更想说“大约 3 秒”而不是“3.4 秒”。
            return Component.translatable(KEY_SECONDS_DECIMAL, oneDecimal(seconds));
        }

        long totalSeconds = Math.round(seconds);
        long totalMinutes = totalSeconds / SECONDS_PER_MINUTE;
        if (totalMinutes < MINUTES_PER_HOUR) {
            return Component.translatable(KEY_MINUTES_SECONDS,
                    totalMinutes, totalSeconds % SECONDS_PER_MINUTE);
        }

        long totalHours = totalMinutes / MINUTES_PER_HOUR;
        if (totalHours < HOURS_PER_DAY) {
            return Component.translatable(KEY_HOURS,
                    totalHours, totalMinutes % MINUTES_PER_HOUR, totalSeconds % SECONDS_PER_MINUTE);
        }

        return Component.translatable(KEY_DAYS,
                totalHours / HOURS_PER_DAY,
                totalHours % HOURS_PER_DAY,
                totalMinutes % MINUTES_PER_HOUR,
                totalSeconds % SECONDS_PER_MINUTE);
    }

    /**
     * 一位小数，小数点写死。
     *
     * <p>该值会被插入翻译模式里，所以分隔符必须是模式所期望的那个；{@code Locale.ROOT} 让它保持
     * 普通的小数点，而不会跟随客户端的数字格式变成模式并未描述的逗号。</p>
     */
    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
