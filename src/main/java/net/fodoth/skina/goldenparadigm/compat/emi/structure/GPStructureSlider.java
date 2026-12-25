package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.IntConsumer;

/**
 * 结构页底部的滑条（层数与等级共用）。
 *
 * <p>标签在左，轨道占满剩余宽度，数值居中显示在轨道上；与左侧材料网格的滚动条同一套双色：
 * 亮边框、暗槽、浅色滑块。层数滑条最左侧多一个「全部」档。</p>
 */
public class GPStructureSlider extends Widget {

    private static final int TRACK_HEIGHT = 9;
    private static final int BORDER = 1;
    private static final int MIN_THUMB = 8;
    private static final int LABEL_GAP = 3;
    private static final int LABEL_COLOUR = 0xFF404040;
    private static final int CENTER_COLOUR = 0xFFFFFFFF;

    private static final int TRACK_BORDER_COLOUR = 0xFF8B8B8B;
    private static final int TRACK_COLOUR = 0xFF373737;
    private static final int MARKER_COLOUR = 0xFFC6C6C6;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final String labelKey;
    private final boolean allOption;

    private int count;
    private int value;
    private IntConsumer listener = value -> {
    };

    /**
     * @param allOption 为 true 时最左档是 0（层数的「全部」），否则档位从 1 开始（等级）
     */
    public GPStructureSlider(int x, int y, int width, int height, String labelKey,
                             int count, boolean allOption) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.labelKey = labelKey;
        this.allOption = allOption;
        this.count = Math.max(1, count);
        this.value = minValue();
    }

    public void onChanged(IntConsumer listener) {
        this.listener = listener;
    }

    public void setCount(int count) {
        this.count = Math.max(1, count);
        this.value = Mth.clamp(this.value, minValue(), maxValue());
    }

    public void setValue(int value) {
        this.value = Mth.clamp(value, minValue(), maxValue());
    }

    public int value() {
        return this.value;
    }

    private int minValue() {
        return this.allOption ? 0 : 1;
    }

    private int maxValue() {
        return this.count;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, this.width, this.height);
    }

    private Component label() {
        return Component.translatable(this.labelKey);
    }

    private Component valueLabel() {
        if (this.allOption && this.value == 0) {
            return Component.translatable("gui.goldenparadigm.structure.layer.all");
        }
        return Component.translatable("gui.goldenparadigm.structure.value",
                this.value, this.count);
    }

    private int labelWidth() {
        return Minecraft.getInstance().font.width(label());
    }

    private int trackLeft() {
        return this.x + labelWidth() + LABEL_GAP;
    }

    private int trackWidth() {
        return Math.max(MIN_THUMB, this.width - labelWidth() - LABEL_GAP);
    }

    private int trackTop() {
        return this.y + (this.height - TRACK_HEIGHT) / 2;
    }

    /** 只有滑条轨道本身参与点击与滚轮，控件外接矩形不算。 */
    private boolean trackContains(int mouseX, int mouseY) {
        int left = trackLeft();
        int top = trackTop();
        return mouseX >= left && mouseX < left + trackWidth()
                && mouseY >= top && mouseY < top + TRACK_HEIGHT;
    }

    /** 滚轮在轨道上时逐档切换。 */
    public boolean mouseScrolled(int mouseX, int mouseY, double amount) {
        if (amount == 0.0 || !trackContains(mouseX, mouseY)) {
            return false;
        }
        int wanted = Mth.clamp(this.value - (int) Math.signum(amount),
                minValue(), maxValue());
        if (wanted == this.value) {
            return true;
        }
        this.value = wanted;
        this.listener.accept(wanted);
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int left = trackLeft();
        int top = trackTop();
        int right = left + trackWidth();
        int bottom = top + TRACK_HEIGHT;

        // 亮边框 + 暗槽，和左侧分页网格的滚动条同一种画法。
        graphics.fill(left, top, right, bottom, TRACK_BORDER_COLOUR);
        graphics.fill(left + BORDER, top + BORDER, right - BORDER, bottom - BORDER,
                TRACK_COLOUR);

        int innerLeft = left + BORDER;
        int innerWidth = trackWidth() - BORDER * 2;
        int options = maxValue() - minValue() + 1;
        int thumb = Math.max(MIN_THUMB, innerWidth / Math.max(1, options));
        int travel = innerWidth - thumb;
        int span = Math.max(1, maxValue() - minValue());
        int offset = Math.round(travel * (this.value - minValue()) / (float) span);
        graphics.fill(innerLeft + offset, top + BORDER + 1,
                innerLeft + offset + thumb, bottom - BORDER - 1, MARKER_COLOUR);

        var font = Minecraft.getInstance().font;
        graphics.drawString(font, label(), this.x,
                top + (TRACK_HEIGHT - 8) / 2, LABEL_COLOUR, false);
        Component center = valueLabel();
        graphics.drawString(font, center, left + (trackWidth() - font.width(center)) / 2,
                top + (TRACK_HEIGHT - 8) / 2, CENTER_COLOUR, true);
    }

    public boolean pickAt(int mouseX, int mouseY) {
        if (!trackContains(mouseX, mouseY)) {
            return false;
        }
        int innerLeft = trackLeft() + BORDER;
        int innerWidth = Math.max(1, trackWidth() - BORDER * 2);
        double progress = (mouseX - innerLeft) / (double) innerWidth;
        int span = Math.max(1, maxValue() - minValue());
        int wanted = minValue()
                + (int) Math.round(Math.clamp(progress, 0.0, 1.0) * span);
        wanted = Mth.clamp(wanted, minValue(), maxValue());
        if (wanted == this.value) {
            return true;
        }
        this.value = wanted;
        this.listener.accept(wanted);
        return true;
    }
}
