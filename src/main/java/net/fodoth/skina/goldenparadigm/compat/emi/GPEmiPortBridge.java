package net.fodoth.skina.goldenparadigm.compat.emi;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPPortScreenBridge;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.config.EmiConfig;
import dev.emi.emi.runtime.EmiFavorites;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPPortScreen;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientView;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * 端口窗口的查看器接缝的 EMI 实现。
 *
 * <p>{@link AbstractGPPortScreen} 只声明「查配方、查用途、加收藏」这三个动作与它们各自的按键，
 * 这里把动作转给 {@code EmiApi} 与 {@code EmiFavorites}，按键转给 {@code EmiConfig}——
 * 因此改过键的玩家在这里也与在配方页里一致，而不是只有 R 与 U。</p>
 *
 * <p>EMI 缺席时 {@link #instance()} 返回 {@code null}，端口窗口于是把这三个动作用作静默跳过，
 * 其余部分照常工作。</p>
 */
public final class GPEmiPortBridge implements IGPPortScreenBridge {

    private static final String EMI = "emi";

    /**
     * 唯一的适配器。
     *
     * <p>它没有状态，因此建一份就够了。静态字段与构造器都不点名 EMI 的类型，
     * 所以本类即使在没有 EMI 的环境里也能被加载——真正会碰到 EMI 的只有下面几个方法体。</p>
     */
    private static final GPEmiPortBridge INSTANCE = new GPEmiPortBridge();

    private GPEmiPortBridge() {
    }

    /**
     * EMI 在场时给出适配器，否则返回 {@code null}。
     *
     * <p>先问 ModList，令「EMI 未安装」这种最常见的情形根本不去碰 EMI 的类；
     * 再兜住可能的链接失败（例如其依赖缺席），因为那对端口窗口来说与缺席没有区别。</p>
     */
    @Nullable
    public static IGPPortScreenBridge instance() {
        if (!ModList.get().isLoaded(EMI)) {
            return null;
        }
        try {
            return INSTANCE;
        } catch (LinkageError | RuntimeException unavailable) {
            return null;
        }
    }

    @Override
    public boolean isFavoriteKey(int keyCode, int scanCode) {
        return EmiConfig.favorite.matchesKey(keyCode, scanCode);
    }

    @Override
    public boolean isViewRecipesKey(int keyCode, int scanCode) {
        return EmiConfig.viewRecipes.matchesKey(keyCode, scanCode);
    }

    @Override
    public boolean isViewUsesKey(int keyCode, int scanCode) {
        return EmiConfig.viewUses.matchesKey(keyCode, scanCode);
    }

    @Override
    public void displayRecipes(IGPStackIngredientView ingredient) {
        EmiIngredient emi = unwrap(ingredient);
        if (emi != null) {
            EmiApi.displayRecipes(emi);
        }
    }

    @Override
    public void displayUses(IGPStackIngredientView ingredient) {
        EmiIngredient emi = unwrap(ingredient);
        if (emi != null) {
            EmiApi.displayUses(emi);
        }
    }

    @Override
    public void addFavorite(IGPStackIngredientView ingredient) {
        EmiIngredient emi = unwrap(ingredient);
        if (emi != null) {
            EmiFavorites.addFavorite(emi);
        }
    }

    /**
     * 把中性视图还原成 EMI 素材。
     *
     * <p>只有 {@link EmiIngredientView} 携带 EMI 素材；别的视图（API 层自带的物品兜底）与 EMI
     * 无关，因此在这里给不出任何查看器动作——那正是查看器缺席时调用方所处的情形。</p>
     */
    @Nullable
    private static EmiIngredient unwrap(@Nullable IGPStackIngredientView ingredient) {
        return ingredient instanceof EmiIngredientView view ? view.ingredient() : null;
    }
}
