package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.stack.EmiStack;
import net.fodoth.skina.goldenparadigm.compat.thaumcraft.GPScexAspectBridge;

/**
 * 把要素转成查看器自己的 EMI 条目（scex/TMRV 可用时）。
 *
 * <p>放在已经依赖 EMI 的包里：桥接类本身必须在没有 EMI 时也能加载，不能在它的签名里出现
 * {@code EmiStack}。</p>
 */
public final class GPAspectEmiStacks {

    private GPAspectEmiStacks() {
    }

    /** 要素作为查看器条目的形式，或 {@code null}。 */
    public static EmiStack of(String tag) {
        Object stack = GPScexAspectBridge.stackFor(tag);
        return stack instanceof EmiStack emi ? emi : null;
    }
}
