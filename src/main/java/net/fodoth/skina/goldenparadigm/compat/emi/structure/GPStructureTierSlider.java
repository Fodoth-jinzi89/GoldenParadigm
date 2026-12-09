package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.IntConsumer;

/**
 * 结构页底部的等级滑条，与左侧材料网格的滚动条同一套双色：亮边框、暗槽、浅色滑块。
 */
public class GPStructureTierSlider extends Widget {

    private static final int TRACK_HEIGHT = 9;
    private static final int BORDER = 1;
    private static final int MIN_THUMB = 8;
    private static final int LABEL_GAP = 3;
    private static final int TEXT_COLOUR = 0xFF404040;

    private static final int TRACK_BORDER_COLOUR = 0xFF8B8B8B;
    private static final int TRACK_COLOUR = 0xFF373737;
    private static final int MARKER_COLOUR = 0xFFC6C6C6;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final int tierCount;

    private int tier = 1;
    private IntConsumer listener = value -> {
    };

    public GPStructureTierSlider(int x, int y, int width, int height, int tierCount) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.tierCount = Math.max(1, tierCount);
    }

    public void onChanged(IntConsumer listener) {
        this.listener = listener;
    }

    public void setTier(int tier) {
        this.tier = Mth.clamp(tier, 1, this.tierCount);
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, this.width, this.height);
    }

    private Component label() {
        return Component.translatable("gui.goldenparadigm.structure.tier", this.tier,
                this.tierCount);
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

    /** 滚轮在轨道上时逐级切换。 */
    public boolean mouseScrolled(int mouseX, int mouseY, double amount) {
        if (amount == 0.0 || !trackContains(mouseX, mouseY)) {
            return false;
        }
        int wanted = Mth.clamp(this.tier - (int) Math.signum(amount), 1, this.tierCount);
        if (wanted == this.tier) {
            return true;
        }
        this.tier = wanted;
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
        int thumb = Math.max(MIN_THUMB, innerWidth / Math.max(1, this.tierCount));
        int travel = innerWidth - thumb;
        int steps = Math.max(1, this.tierCount - 1);
        int offset = Math.round(travel * (this.tier - 1) / (float) steps);
        graphics.fill(innerLeft + offset, top + BORDER + 1,
                innerLeft + offset + thumb, bottom - BORDER - 1, MARKER_COLOUR);

        graphics.drawString(Minecraft.getInstance().font, label(), this.x,
                top + (TRACK_HEIGHT - 8) / 2, TEXT_COLOUR, false);
    }

    public boolean pickAt(int mouseX, int mouseY) {
        if (!trackContains(mouseX, mouseY)) {
            return false;
        }
        int innerLeft = trackLeft() + BORDER;
        int innerWidth = Math.max(1, trackWidth() - BORDER * 2);
        double progress = (mouseX - innerLeft) / (double) innerWidth;
        int steps = Math.max(1, this.tierCount - 1);
        int wanted = 1 + (int) Math.round(Math.clamp(progress, 0.0, 1.0) * steps);
        wanted = Mth.clamp(wanted, 1, this.tierCount);
        if (wanted == this.tier) {
            return true;
        }
        this.tier = wanted;
        this.listener.accept(wanted);
        return true;
    }
}
