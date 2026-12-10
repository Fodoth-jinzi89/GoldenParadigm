package net.fodoth.skina.goldenparadigm.api.multiblock.port;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

import org.jetbrains.annotations.Nullable;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;

/**
 * 端口内容旁显示的数量角标。
 *
 * <p>只要装了 AE2 就交给它的格式化器处理，因为 AE2 终端对每条存储条目用的就是它，本模组自己的配方
 * 页面也已经在用：四位以内的数量完整显示，更长的按千位缩写。共用同一个格式化器，可以避免同一个数量
 * 在相隔一次点击的两个界面里呈现出两种形态。</p>
 *
 * <p>这里只留一层皮：真正的 AE2 查找在实现侧（{@code impl/common/port/GPAe2AmountFormatter}），
 * 由模组主类在启动时通过 {@link #installFormatter(IGPPortAmountFormatter)} 装进来。未安装格式化器时退回
 * {@link Long#toString(long)}，也就是不做任何缩写。</p>
 */
public final class GPPortAmounts {

    /** 已安装的格式化器，未安装时为 {@code null}。 */
    @Nullable
    private static volatile IGPPortAmountFormatter formatter;

    private GPPortAmounts() {
    }

    /**
     * 安装数量格式化器，由模组主类在启动时调用一次。
     *
     * <p>重复安装只是替换同一个引用，因此幂等；传 {@code null} 会退回不缩写的默认行为，便于测试。</p>
     *
     * @param formatter 格式化器，允许为 {@code null}
     */
    public static void installFormatter(@Nullable IGPPortAmountFormatter formatter) {
        GPPortAmounts.formatter = formatter;
    }

    /** 单行的标签：物品为数量，流体为以 mB 计的数量。 */
    static String format(GPRecipeStack stack) {
        boolean item = stack.kind() == GPRecipeStackKind.ITEM;
        String formatted = number(stack.amount(), item);
        return item ? formatted : formatted + " mB";
    }

    /**
     * 只返回数字，供自带单位或完全不用单位的调用方使用。
     *
     * <p>这样的调用方就是配方页面的槽位角标：它显示与 AE 终端相同的数值，且不追加后缀，
     * 因为流体自身的提示框已经写明了单位。</p>
     */
    public static String number(long amount, boolean item) {
        IGPPortAmountFormatter installed = formatter;
        return installed == null ? Long.toString(amount) : installed.number(amount, item);
    }
}
