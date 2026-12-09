package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.fodoth.skina.goldenparadigm.util.GPNumberInputFormat;
import net.minecraft.client.gui.components.EditBox;

import java.util.function.Predicate;

/**
 * 一个输入框，以及它已发出但还没看到回显的那个值。
 *
 * <p>端口实体与主机都要等数据包落地才回报字段，所以在编辑与回显之间，窗口读到的还是旧值。
 * 直接把它写回输入框，编辑就会看起来抖动一两帧。把已发出的文本留在这里，回显便能认出自己
 * 这份过时的读数、先不动输入框，直到服务器跟上；一旦服务器回报的值不同，那就是它归一化后
 * 的答案，以它为准。</p>
 *
 * <p>留存的文本按输入框的显示形式比较，而不是按上线时的形式：优先级框显示 {@code 1,600}，
 * 拿 {@code 1600} 去比永远不会相等，字段就会一直停在待定值上。</p>
 *
 * <p>数字字段还有一道会变动的上限：拆掉能量仓会降低超频上限，而高于新上限的存量值是主机
 * 会悄悄削减的。上限在入口处就生效，输入框因此不会给出主机会拒绝的数字，读回超出上限的值
 * 也显示为上限本身。</p>
 */
public final class GPEchoField {

    /**
     * 字段文本与其存储值的关系。
     *
     * <p>{@link #TEXT} 原样透传，正合端口模式与频道列表所需：它们只是碰巧在分隔符之间含有
     * 数字，加千位分隔反而是错的。</p>
     */
    public enum Kind {
        TEXT,
        /** 单个整数，带千位分隔显示。 */
        NUMBER,
        /** 单个整数，带可能为 0 的上限，0 表示「无上限」。 */
        NUMBER_CAPPED
    }

    private final EditBox box;
    private final Kind kind;
    private String pending;

    public GPEchoField(EditBox box) {
        this(box, Kind.TEXT);
    }

    public GPEchoField(EditBox box, Kind kind) {
        this.box = box;
        this.kind = kind;
    }

    public EditBox box() {
        return this.box;
    }

    /** 记下刚发出的内容，按输入框将显示的形式。 */
    public void sent(String shownText) {
        this.pending = shownText;
    }

    /** 记下刚发出的内容，来源是上线时的值。 */
    public void sentValue(int value) {
        this.pending = displayText(value);
    }

    /**
     * 采用存储文本，除非还有一次发送在途。
     *
     * <p>发送在途时输入框保留玩家输入的文本。存储值与待定值相同说明往返已完成，恢复正常回显；
     * 不同则说明服务器做了归一化，按修正写入。</p>
     */
    public void echo(String stored) {
        echo(stored, stored::equals);
    }

    /**
     * 采用存储文本，由调用方判断这次发送是否已落地。
     *
     * <p>清空名称正是它的由来：清空后读回的不是空串，而是方块的默认措辞，字符串相等分不出
     * 往返完成与过时读数。判定函数收到在途值，回答实体是否已跟上。</p>
     */
    public void echo(String stored, Predicate<String> landed) {
        if (this.box.isFocused()) {
            return;
        }
        if (this.pending != null) {
            if (!landed.test(this.pending)) {
                return;
            }
            this.pending = null;
        }
        if (!stored.equals(this.box.getValue())) {
            this.box.setValue(stored);
        }
    }

    /**
     * 采用存储的数字，并在入口处按上限截断。
     *
     * @param ceiling 输入框允许显示的最大值，{@code 0} 表示无上限
     */
    public void echoNumber(int stored, int ceiling) {
        int shown = clamp(stored, ceiling);
        if (this.box.isFocused()) {
            return;
        }
        String text = displayText(shown);
        if (this.pending != null) {
            if (!text.equals(this.pending)) {
                return;
            }
            this.pending = null;
        }
        if (!text.equals(this.box.getValue())) {
            this.box.setValue(text);
        }
    }

    /**
     * 输入框当前的数字含义。
     *
     * @param fallback 无法解析时的取值，同时也是下限：低于它的会被抬到它，所以输入框显示的
     *                 永远是真正会被存储的值
     */
    public int value(int fallback, int ceiling) {
        Integer parsed = GPNumberInputFormat.parseInt(this.box.getValue());
        int typed = parsed == null ? fallback : parsed;
        if (typed < fallback) {
            typed = fallback;
        }
        return clamp(typed, ceiling);
    }

    /** 是否还有一次发送在途。 */
    public boolean inFlight() {
        return this.pending != null;
    }

    /**
     * 某个值是否已经是最后发出的那个。
     *
     * <p>只与在途值比较，这样重新输入一个修正值不会被误判成「未改动」而被悄然丢弃。</p>
     */
    public boolean matches(String value) {
        return this.pending != null && this.pending.equals(value);
    }

    /** 存储值的文本形式，{@code sent} 与 {@code echo} 都用它。 */
    public String displayText(int value) {
        return this.kind == Kind.TEXT ? String.valueOf(value) : GPNumberInputFormat.group(value);
    }

    /** 上限为 0 表示「无上限」，不是「什么都装不下」。 */
    private static int clamp(int value, int ceiling) {
        return ceiling > 0 && value > ceiling ? ceiling : value;
    }

    /** 这个字段装的是一个整数，而不是自由形式的列表。 */
    public boolean numeric() {
        return this.kind != Kind.TEXT;
    }
}
