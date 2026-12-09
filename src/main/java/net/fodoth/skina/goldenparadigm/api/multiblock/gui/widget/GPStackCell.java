package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.fodoth.skina.goldenparadigm.compat.emi.GPEmiStacks;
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
 */
public final class GPStackCell {

    private GPStackCell() {
    }

    public static void draw(GuiGraphics graphics, Font font, GPRecipeStack stack,
                            int x, int y, boolean showAmount) {
        drawIcon(graphics, stack, x, y);
        if (showAmount) {
            drawAmount(graphics, font, stack, x, y);
        }
    }

    /** 只画图标，不算数量。 */
    public static void drawIcon(GuiGraphics graphics, GPRecipeStack stack, int x, int y) {
        if (stack.kind() == GPRecipeStack.Kind.ITEM) {
            var item = stack.toItemStack();
            if (!item.isEmpty()) {
                graphics.renderItem(item, x, y);
                graphics.renderItemDecorations(
                        Minecraft.getInstance().font, item, x, y);
            }
            return;
        }
        EmiIngredient emi = ingredient(stack, null);
        if (emi != null && !emi.isEmpty()) {
            emi.render(graphics, x, y, 0.0F);
        }
    }

    /** 右下角数量文本；EMI 自己只给物品画数量，其余种类由这里补。 */
    public static void drawAmount(GuiGraphics graphics, Font font, GPRecipeStack stack,
                                  int x, int y) {
        Component text = Component.literal(GPPortAmounts.number(stack.amount(), counted(stack)));
        int width = font.width(text);
        // EMI 的图标可能走延迟批次，文本抬高 z 才能始终压在图标与相邻格子上面。
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 200.0F);
        graphics.drawString(font, text, x + 17 - width, y + 9, 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    private static boolean counted(GPRecipeStack stack) {
        return stack.kind() == GPRecipeStack.Kind.ITEM
                || stack.kind() == GPRecipeStack.Kind.ESSENTIA;
    }

    /** 转成 EMI 原料；无法表示时返回 {@code null}。 */
    @Nullable
    public static EmiIngredient ingredient(GPRecipeStack stack,
                                           @Nullable HolderLookup.Provider registries) {
        return GPEmiStacks.toEmiIngredient(stack, registries);
    }

    /** EMI 的 tooltip；EMI 给不出文本时退回本地化名。 */
    public static List<Component> tooltip(GPRecipeStack stack,
                                          @Nullable HolderLookup.Provider registries) {
        EmiIngredient emi = ingredient(stack, registries);
        if (emi != null) {
            var stacks = emi.getEmiStacks();
            if (!stacks.isEmpty()) {
                List<Component> lines = stacks.getFirst().getTooltipText();
                if (!lines.isEmpty()) {
                    return lines;
                }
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

    @Nullable
    public static EmiIngredient ingredientOf(GPRecipeStack stack) {
        if (stack.kind() != GPRecipeStack.Kind.ITEM) {
            return null;
        }
        var item = stack.toItemStack();
        return item.isEmpty() ? null : EmiStack.of(item);
    }
}
