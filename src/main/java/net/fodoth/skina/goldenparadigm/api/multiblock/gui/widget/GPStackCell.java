package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientResolver;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPStackIngredientView;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortAmounts;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 一个反应栈在界面里的统一画法：图标 + 右下角数量。
 *
 * <p>端口窗口、主机产量估计、EMI 配方页与多方块材料页都走这里，所以同一种流体/化学品/要素
 * 在任何界面里的贴图、染色和数量格式都一致。</p>
 *
 * <p>本类住在 API 层，不能点名任何实现包（尤其是 EMI 兼容层）。把条目转成可绘制物的那一段
 * 由实现侧通过 {@link #setIngredientResolver} 注入，注入的东西是一份中性的 {@link IGPStackIngredientView}；
 * 未注入时——也就是 EMI 缺席时——非物品条目只是不画图标，而不是让整个窗口失败。
 * 物品与数量的绘制从不依赖该钩子。</p>
 */
public final class GPStackCell {

    @Nullable
    private static IGPStackIngredientResolver ingredientResolver;

    private GPStackCell() {
    }

    /**
     * 注册转换钩子，由实现侧调用。
     *
     * <p>只应由兼容层注册一次；传 {@code null} 可退回「无转换」状态，此时非物品条目不再有图标。</p>
     */
    public static void setIngredientResolver(@Nullable IGPStackIngredientResolver resolver) {
        ingredientResolver = resolver;
    }

    /** 当前是否已注册转换钩子；EMI 缺席时为 {@code false}。 */
    public static boolean hasIngredientResolver() {
        return ingredientResolver != null;
    }

    /** 数量角标的最大宽度，按三位数预留。 */
    private static final String MAX_AMOUNT_TEXT = "999";

    public static void draw(GuiGraphics graphics, Font font, GPRecipeStack stack,
                            int x, int y, boolean showAmount) {
        drawIcon(graphics, stack, x, y);
        if (showAmount) {
            drawAmount(graphics, font, stack, x, y);
        }
    }

    /** 只画图标，不算数量。 */
    public static void drawIcon(GuiGraphics graphics, GPRecipeStack stack, int x, int y) {
        if (stack.kind() == GPRecipeStackKind.ITEM) {
            var item = stack.toItemStack();
            if (!item.isEmpty()) {
                graphics.renderItem(item, x, y);
                // 数量由 drawAmount 统一画；这里改成 1 件只为保留耐久条等非数量装饰。
                graphics.renderItemDecorations(Minecraft.getInstance().font,
                        item.copyWithCount(1), x, y);
            }
            return;
        }
        IGPStackIngredientView view = ingredient(stack, null);
        if (view != null && !view.isEmpty()) {
            view.render(graphics, x, y, 0.0F);
        }
    }

    /** 右下角数量文本；查看器自己只给物品画数量，其余种类由这里补。 */
    public static void drawAmount(GuiGraphics graphics, Font font, GPRecipeStack stack,
                                  int x, int y) {
        drawTextAmount(graphics, font,
                Component.literal(GPPortAmounts.number(stack.amount(), counted(stack))), x, y);
    }

    /** 物品数量角标；四位以上会缩到三位数的宽度。 */
    public static void drawItemAmount(GuiGraphics graphics, Font font, long amount,
                                      int x, int y) {
        drawTextAmount(graphics, font, Component.literal(Long.toString(amount)), x, y);
    }

    /**
     * 右下角数量文本的统一画法。
     *
     * <p>以格子右下角为锚点；文本超过三位数宽度时整体缩小，保证角标不会伸出槽位。
     * 未缩放时与原来的 {@code x + 17 - width, y + 9} 完全重合。</p>
     */
    public static void drawTextAmount(GuiGraphics graphics, Font font, Component text,
                                      int x, int y) {
        int width = font.width(text);
        float scale = Math.min(1.0F,
                font.width(MAX_AMOUNT_TEXT) / (float) Math.max(1, width));
        // 查看器的图标可能走延迟批次，文本抬高 z 才能始终压在图标与相邻格子上面。
        graphics.pose().pushPose();
        graphics.pose().translate(x + 17.0F, y + 17.0F, 200.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, -width, -8, 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    private static boolean counted(GPRecipeStack stack) {
        return stack.kind() == GPRecipeStackKind.ITEM
                || stack.kind() == GPRecipeStackKind.ESSENTIA;
    }

    /**
     * 转成中性视图；无法表示或尚未注册转换钩子时返回 {@code null}。
     *
     * <p>钩子缺席正是「查看器未安装」的情形：这里返回 {@code null}，调用方据此跳过绘制，
     * 而不是抛异常。</p>
     */
    @Nullable
    public static IGPStackIngredientView ingredient(GPRecipeStack stack,
                                                    @Nullable HolderLookup.Provider registries) {
        IGPStackIngredientResolver resolver = ingredientResolver;
        return resolver == null ? null : resolver.resolve(stack, registries);
    }

    /** 查看器给出的 tooltip；给不出文本时退回本地化名。 */
    public static List<Component> tooltip(GPRecipeStack stack,
                                          @Nullable HolderLookup.Provider registries) {
        IGPStackIngredientView view = ingredient(stack, registries);
        if (view != null) {
            List<Component> lines = view.tooltip();
            if (lines != null && !lines.isEmpty()) {
                return lines;
            }
        }
        return List.of(name(stack));
    }

    public static Component name(GPRecipeStack stack) {
        return switch (stack.kind()) {
            case ITEM -> {
                var item = stack.toItemStack();
                yield item.isEmpty() ? Component.literal(stack.id().toString())
                        : item.getHoverName();
            }
            case FLUID -> {
                var fluid = stack.toFluidStack();
                yield fluid.isEmpty() ? Component.literal(stack.id().toString())
                        : fluid.getHoverName();
            }
            default -> Component.literal(stack.id().toString());
        };
    }

    /**
     * 物品条目的中性视图；其余种类为 {@code null}。
     *
     * <p>这是转换钩子缺席时的兜底：查看器在场时 {@link #ingredient} 已经能给出更完整的视图，
     * 只有物品这一种能在本层自己表示。</p>
     */
    @Nullable
    public static IGPStackIngredientView ingredientOf(GPRecipeStack stack) {
        if (stack.kind() != GPRecipeStackKind.ITEM) {
            return null;
        }
        var item = stack.toItemStack();
        return item.isEmpty() ? null : new GPStackItemView(item);
    }
}
