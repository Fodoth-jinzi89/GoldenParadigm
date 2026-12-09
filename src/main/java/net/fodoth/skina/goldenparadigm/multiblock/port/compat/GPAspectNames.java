package net.fodoth.skina.goldenparadigm.multiblock.port.compat;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;

/**
 * 要素名称，在 Thaumcraft 的类位于编译路径上时解析。
 *
 * <p>放在这里而不是放在显示名称的界面类里：那个界面是通用 UI 类，从它点名 {@code Aspect} 会让整个
 * 文件依赖 IDE 模型里存在 Thaumcraft，而并非每次同步都有。所有触碰该 mod API 的东西都住在这个包里，
 * 外部调用方通过一个普通字符串来取用。</p>
 */
public final class GPAspectNames {

    private GPAspectNames() {
    }

    /**
     * 要素的显示名称，无法解析时为 {@code null}。
     *
     * <p>用 {@code displayName()} 而不是 {@code getName()}：前者是翻译后的组件，后者是原始英文回退，
     * 而窗口说的是玩家自己的语言。</p>
     */
    @Nullable
    public static Component of(String tag) {
        if (tag == null) {
            return null;
        }
        try {
            var aspect = Aspect.getAspect(tag);
            return aspect == null ? null : aspect.displayName();
        } catch (NoClassDefFoundError absent) {
            return null;
        }
    }
}
