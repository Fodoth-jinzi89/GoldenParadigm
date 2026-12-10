package net.fodoth.skina.goldenparadigm.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 把 EMI 的素材包装成 API 层认得的 {@link IGPStackIngredientView}。
 *
 * <p>这是 API 与 EMI 之间唯一的适配器：{@link IGPStackIngredientView} 只声明「是否为空、怎么画、
 * 悬停显示什么」，这里把这三问转给 EMI 自己的 {@link EmiIngredient}，因此端口窗口与主机
 * 产量列表画出来的东西与 EMI 配方页上的完全一致，而 API 层不必导入 {@code dev.emi}。</p>
 */
public final class EmiIngredientView implements IGPStackIngredientView {

    private final EmiIngredient ingredient;

    private EmiIngredientView(EmiIngredient ingredient) {
        this.ingredient = ingredient;
    }

    /**
     * 包装一份 EMI 素材。
     *
     * @param ingredient EMI 素材，可为 {@code null}
     * @return 包装后的视图；素材为 {@code null} 或为空时返回 {@code null}，
     *         使调用方按「无法表示」处理，而不是画一个空图标
     */
    @Nullable
    public static EmiIngredientView of(@Nullable EmiIngredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return null;
        }
        return new EmiIngredientView(ingredient);
    }

    /** 被包装的 EMI 素材本体；查看器动作（查配方、查用途、收藏）需要它。 */
    public EmiIngredient ingredient() {
        return this.ingredient;
    }

    @Override
    public boolean isEmpty() {
        return this.ingredient.isEmpty();
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta) {
        this.ingredient.render(graphics, x, y, delta);
    }

    /**
     * 该素材的悬停文本。
     *
     * <p>取第一份 EMI 堆叠的提示，与 EMI 自己在配方页里显示的相同；素材本身为空时返回空表，
     * 调用方据此退回本地化名。</p>
     */
    @Override
    public List<Component> tooltip() {
        var stacks = this.ingredient.getEmiStacks();
        return stacks.isEmpty() ? List.of() : stacks.getFirst().getTooltipText();
    }
}
