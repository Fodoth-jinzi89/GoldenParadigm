package net.fodoth.skina.goldenparadigm.api.multiblock.gui;

/**
 * 端口窗口与物品查看器之间的接缝。
 *
 * <p>端口窗口的存储网格按查看器自己的方式摆布：悬停显示同样的提示框，点左键查配方、
 * 右键查用途，某个键把条目加进收藏。这些都属可选模组的语义，因此本类只声明这组动作，
 * 由实现侧用自己那套查看器回答；{@code emiBridge()} 给不出实现时，本类就当查看器缺席，
 * 一切查看器动作静默跳过，窗口其余部分照常工作。</p>
 */
public interface IGPPortScreenBridge {

    /** 该按键是否是查看器的「加进收藏」键。 */
    boolean isFavoriteKey(int keyCode, int scanCode);

    /** 该按键是否是查看器的「查看配方」键。 */
    boolean isViewRecipesKey(int keyCode, int scanCode);

    /** 该按键是否是查看器的「查看用途」键。 */
    boolean isViewUsesKey(int keyCode, int scanCode);

    /** 打开这一堆的配方页。 */
    void displayRecipes(IGPStackIngredientView ingredient);

    /** 打开这一堆的用途页。 */
    void displayUses(IGPStackIngredientView ingredient);

    /** 把这一堆加进查看器的收藏夹。 */
    void addFavorite(IGPStackIngredientView ingredient);
}
