package net.fodoth.skina.goldenparadigm.compat.jei.structure;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IJeiKeyMapping;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 结构页自绘物品的 R/U 跳转。
 *
 * <p>页里的材料与候选是画出来的，不是 JEI 槽位，所以没有现成的查询入口。这里按 JEI 自己的
 * 键位设置判断按下的键，再用公开的 runtime API 构造 focus 并打开配方界面——效果与悬停槽位后
 * 按 R/U 相同。</p>
 */
public final class GPStructureJeiLookup {

    @Nullable
    private static IJeiRuntime runtime;

    private GPStructureJeiLookup() {
    }

    public static void install(@Nullable IJeiRuntime installed) {
        runtime = installed;
    }

    /**
     * 按 JEI 的键位尝试跳转。
     *
     * @param uses true 为 U（用途），false 为 R（配方）
     * @return 键匹配并已打开配方界面时为 true
     */
    public static boolean show(ItemStack stack, boolean uses, InputConstants.Key key) {
        IJeiRuntime current = runtime;
        if (current == null || stack.isEmpty() || key == null) {
            return false;
        }
        IJeiKeyMapping mapping = uses
                ? current.getKeyMappings().getShowUses()
                : current.getKeyMappings().getShowRecipe();
        if (mapping == null || mapping.isUnbound() || !mapping.isActiveAndMatches(key)) {
            return false;
        }
        IFocus<ItemStack> focus = current.getJeiHelpers().getFocusFactory().createFocus(
                uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT,
                VanillaTypes.ITEM_STACK, stack);
        current.getGuiRuntime().getRecipesGui().show(List.of(focus));
        return true;
    }
}
