package net.fodoth.skina.goldenparadigm.impl.client.gui;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientView;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackCell;
import net.fodoth.skina.goldenparadigm.compat.emi.EmiIngredientView;
import net.fodoth.skina.goldenparadigm.compat.emi.GPEmiStacks;
import net.neoforged.fml.ModList;

/**
 * 把 EMI 兼容层接到 API 侧的 {@link GPStackCell} 上。
 *
 * <p>{@code GPStackCell} 住在 API 层，不能点名 {@code compat.emi}，因此它只声明一个可注册的
 * 转换钩子，钩子的产物是中性视图 {@link IGPStackIngredientView}；这里在客户端窗口构造时
 * 把 EMI 的实现注册进去，并把 EMI 素材包进 {@link EmiIngredientView}。EMI 缺席时什么都不注册，
 * 格子于是只画物品，而不是抛异常。</p>
 *
 * <p>注册是幂等的：三个主机窗口与三个端口窗口都会调用，但只有第一次真正生效。</p>
 */
public final class GPEmiStackBinding {

    private static final String EMI = "emi";

    private static boolean installed;

    private GPEmiStackBinding() {
    }

    /** 注册 EMI 转换钩子；重复调用与 EMI 缺席都是安全的。 */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        if (!ModList.get().isLoaded(EMI)) {
            // EMI 不在场：钩子保持未注册，GPStackCell 转为「只画物品」。
            return;
        }
        try {
            // 转换结果包进中性视图；为空时适配器返回 null，GPStackCell 据此跳过图标。
            GPStackCell.setIngredientResolver(
                    (stack, registries) -> EmiIngredientView.of(
                            GPEmiStacks.toEmiIngredient(stack, registries)));
        } catch (LinkageError | RuntimeException unavailable) {
            // 兼容层自身无法加载（例如其依赖缺席）：同样退回「只画物品」。
        }
    }
}
