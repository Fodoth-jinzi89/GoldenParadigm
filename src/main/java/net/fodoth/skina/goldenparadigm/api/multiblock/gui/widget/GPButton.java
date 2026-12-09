package net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * 一个贴图按钮：响应鼠标的底板、表示当前状态的图标，以及说明它的文字。
 *
 * <p>两层互相独立。底板只跟「按住」有关，悬停不算；图标跟按钮所切换的东西走，由调用方传入。
 * 这样点击读起来像按下，而图标始终说明开关倒向哪边；两者合成一张贴图时，光标一靠近
 * 开关就像永远处于按下状态。</p>
 *
 * <p>tooltip 也放在这里：按钮的措辞属于按钮本身，它随所切换的状态变化，把句子留在底板
 * 旁边，窗口才不必再维护一个需要同步的平行开关。</p>
 *
 * <p>几何用面板坐标，单位是图集自己的像素。贴图保留了透明留白，每张都与所属按钮同尺寸，
 * 所以图标按底板的整尺寸在同一原点绘制，而不是手工定位。</p>
 */
public final class GPButton {

    /** 底板与图标的贴图取样位置。 */
    public record Sprite(int u, int v, int width, int height, int pressedU) {
    }

    private final Sprite plate;
    private final Sprite icon;
    private final int x;
    private final int y;
    @Nullable
    private final Supplier<List<Component>> tooltip;

    /**
     * @param plate 底板，同时指明它按下态的贴图所在列
     * @param icon  图标层，其 {@code u} 由调用方按状态挑选
     */
    public GPButton(Sprite plate, Sprite icon, int x, int y) {
        this(plate, icon, x, y, null);
    }

    /**
     * @param tooltip 按钮当前状态对应的文字，在光标落在按钮上时求值。用 Supplier 而非固定
     *                字符串，因为答案随开关翻转而变化。
     */
    public GPButton(Sprite plate, Sprite icon, int x, int y,
                    @Nullable Supplier<List<Component>> tooltip) {
        this.plate = plate;
        this.icon = icon;
        this.x = x;
        this.y = y;
        this.tooltip = tooltip;
    }

    public int x() {
        return this.x;
    }

    public int y() {
        return this.y;
    }

    public int width() {
        return this.plate.width();
    }

    public int height() {
        return this.plate.height();
    }

    /**
     * 同一个按钮，带上一段 tooltip 文字。
     *
     * <p>返回副本而不提供 setter：几何只声明一次并共享，各窗口只附加自己能回答的那段文字。</p>
     */
    public GPButton withTooltip(Supplier<List<Component>> text) {
        return new GPButton(this.plate, this.icon, this.x, this.y, text);
    }

    /** 光标是否落在这个按钮内，坐标系与绘制一致。 */
    public boolean hits(double mouseX, double mouseY, int panelLeft, int panelTop) {
        int left = panelLeft + this.x;
        int top = panelTop + this.y;
        return mouseX >= left && mouseX < left + width()
                && mouseY >= top && mouseY < top + height();
    }

    /**
     * 绘制按钮。
     *
     * @param sheet     两层共用的图集
     * @param held      此刻光标是否正按住这个按钮
     * @param iconU     图标当前状态所在的列
     * @param iconV     图标所在的行，{@code null} 表示不画图标层
     * @param panelLeft 窗口原点，因为按钮存的是面板坐标
     * @param panelTop  窗口原点
     */
    public void draw(GuiGraphics graphics, ResourceLocation sheet,
                     boolean held, int iconU, @Nullable Integer iconV,
                     int panelLeft, int panelTop) {
        drawPlate(graphics, sheet, held, panelLeft, panelTop);
        if (iconV != null) {
            graphics.blit(sheet, panelLeft + this.x, panelTop + this.y,
                    iconU, iconV, width(), height());
        }
    }

    /** 只画底板，供图标另作绘制的按钮使用。 */
    public void drawPlate(GuiGraphics graphics, ResourceLocation sheet, boolean held,
                          int panelLeft, int panelTop) {
        graphics.blit(sheet, panelLeft + this.x, panelTop + this.y,
                held ? this.plate.pressedU() : this.plate.u(), this.plate.v(),
                width(), height());
    }

    /**
     * 光标在按钮上时显示它的 tooltip。
     *
     * @return 是否画了 tooltip，好让调用方停止检查下一个按钮
     */
    public boolean renderTooltip(GuiGraphics graphics, Font font,
                                 double mouseX, double mouseY, int panelLeft, int panelTop) {
        List<Component> lines = tooltipAt(mouseX, mouseY, panelLeft, panelTop);
        if (lines == null || lines.isEmpty()) {
            return false;
        }
        // 单行走普通入口，换行与定位和游戏里其它 tooltip 完全一致；多行走列表形式。
        if (lines.size() == 1) {
            graphics.renderTooltip(font, lines.getFirst(), (int) mouseX, (int) mouseY);
        } else {
            graphics.renderComponentTooltip(font, lines, (int) mouseX, (int) mouseY);
        }
        return true;
    }

    /** 光标此刻所在位置的 tooltip；不在本按钮上时返回 {@code null}。 */
    @Nullable
    public List<Component> tooltipAt(double mouseX, double mouseY, int panelLeft, int panelTop) {
        if (this.tooltip == null || !hits(mouseX, mouseY, panelLeft, panelTop)) {
            return null;
        }
        return this.tooltip.get();
    }

    /**
     * 画出第一个适用 tooltip 的按钮。
     *
     * <p>按钮之间从不重叠，所以第一个命中就是唯一命中；做成静态方法，各窗口不必重复写同一个循环。</p>
     */
    public static void renderTooltips(GuiGraphics graphics, Font font, List<GPButton> buttons,
                                      double mouseX, double mouseY,
                                      int panelLeft, int panelTop) {
        for (GPButton button : buttons) {
            if (button.renderTooltip(graphics, font, mouseX, mouseY, panelLeft, panelTop)) {
                return;
            }
        }
    }
}
