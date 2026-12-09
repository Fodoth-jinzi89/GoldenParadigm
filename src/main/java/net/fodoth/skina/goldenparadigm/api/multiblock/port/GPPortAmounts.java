package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.neoforged.fml.ModList;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;

/**
 * 端口内容旁显示的数量角标。
 *
 * <p>只要装了 AE2 就交给它的格式化器处理，因为 AE2 终端对每条存储条目用的就是它，本模组自己的配方
 * 页面也已经在用：四位以内的数量完整显示，更长的按千位缩写。共用同一个格式化器，可以避免同一个数量
 * 在相隔一次点击的两个界面里呈现出两种形态。</p>
 *
 * <p>AE2 的查找放在 mod 检查与一个嵌套类之后。AE2 在这里是编译期依赖，但运行期并非必需；
 * 若在必定加载的方法里直接点名它的类，缺少该 mod 的整合包会抛出 {@code NoClassDefFoundError}。</p>
 */
public final class GPPortAmounts {

    private GPPortAmounts() {
    }

    /** 单行的标签：物品为数量，流体为以 mB 计的数量。 */
    static String format(GPRecipeStack stack) {
        boolean item = stack.kind() == GPRecipeStack.Kind.ITEM;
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
        return ModList.get().isLoaded("ae2")
                ? Ae2Formatter.format(amount, item)
                : Long.toString(amount);
    }

    /** 单独隔离，只有在确实装了该 mod 时才会解析 AE2 的类。 */
    private static final class Ae2Formatter {

        private Ae2Formatter() {
        }

        static String format(long amount, boolean item) {
            var type = item ? AEKeyType.items()
                    : AEKeyType.fluids();
            return type.formatAmount(amount, AmountFormat.SLOT);
        }
    }
}
