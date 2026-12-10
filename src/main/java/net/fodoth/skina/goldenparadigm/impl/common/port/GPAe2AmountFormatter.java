package net.fodoth.skina.goldenparadigm.impl.common.port;

import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.IGPPortAmountFormatter;
import net.neoforged.fml.ModList;

/**
 * {@link IGPPortAmountFormatter} 的实现：装了 AE2 就用它的数字格式化器。
 *
 * <p>AE2 在这里是编译期依赖，但运行期并非必需；若在必定加载的方法里直接点名它的类，缺少该 mod 的
 * 整合包会抛出 {@code NoClassDefFoundError}。因此 mod 检查留在本类，AE2 的类型全部下沉到嵌套类，
 * 只有确认该 mod 存在时才会被解析。</p>
 */
public final class GPAe2AmountFormatter implements IGPPortAmountFormatter {

    @Override
    public String number(long amount, boolean item) {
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
