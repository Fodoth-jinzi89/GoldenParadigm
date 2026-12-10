package net.fodoth.skina.goldenparadigm.api.multiblock.gui;

import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.core.HolderLookup;
import org.jetbrains.annotations.Nullable;

/**
 * 把反应栈转成中性视图的钩子。
 *
 * <p>由实现侧注册，API 只调用。返回 {@code null} 表示无法表示，绘制因此跳过该图标。</p>
 */
@FunctionalInterface
public interface IGPStackIngredientResolver {
    /**
     * @param stack      要转换的条目
     * @param registries 注册表访问器，可为 {@code null}
     * @return 对应的中性视图，无法表示时为 {@code null}
     */
    @Nullable
    IGPStackIngredientView resolve(GPRecipeStack stack, @Nullable HolderLookup.Provider registries);
}
