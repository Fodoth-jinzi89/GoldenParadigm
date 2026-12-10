package net.fodoth.skina.goldenparadigm.api.multiblock.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 一件可绘制条目的中性视图。
 *
 * <p>API 层不认识 EMI、Mekanism 或任何别的查看器，只知道图像与提示框这三件事：
 * 是否为空、怎么画、悬停时显示什么。实现侧用适配器把自家的堆叠包进这里，
 * 因此本包既不导入也不点名任何可选模组。</p>
 */
public interface IGPStackIngredientView {

    /** 该视图是否为空；为空的视图不会被绘制。 */
    boolean isEmpty();

    /**
     * 把图标画在 {@code (x, y)} 处。
     *
     * @param delta 部分刻，与查看器自己的绘制签名保持一致
     */
    void render(GuiGraphics graphics, int x, int y, float delta);

    /**
     * 悬停提示的文本行。
     *
     * @return 提示行；给不出时返回空表，调用方据此退回本地化名
     */
    List<Component> tooltip();
}
