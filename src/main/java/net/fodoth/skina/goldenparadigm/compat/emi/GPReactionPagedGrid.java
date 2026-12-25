package net.fodoth.skina.goldenparadigm.compat.emi;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackCell;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackGrid;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 带自己滚动条的 3×3 分页槽位网格。
 *
 * <p>EMI 没有公开的滚动控件，所以这个组件自己翻页。槽位本身属于 EMI：手画一个
 * {@code SlotWidget} 看起来一样但没有交互，悬停、tooltip 与 R/U 都不会工作。因此页面只注册
 * 固定数量的槽位，翻页时改每个槽位指向的内容，组件列表保持不变。</p>
 *
 * <p>滚动条故意用面板自己的配色画矩形，而不是贴图：参考布局只标了位置，硬画贴图会让资源包
 * 无法重着色。滚轮与拖动由 {@code GPReactionScrollMixin} 转发。</p>
 */
public class GPReactionPagedGrid extends Widget {

    public static final int TRACK_COLOUR = 0xFF373737;
    public static final int TRACK_BORDER_COLOUR = 0xFF8B8B8B;
    public static final int MARKER_COLOUR = 0xFFC6C6C6;
    private static final int MARKER_MIN_HEIGHT = 14;
    public static final int FRAME_FILL_COLOUR = 0xFF8B8B8B;
    public static final int FRAME_BORDER_COLOUR = 0xFF373737;

    private List<EmiIngredient> stacks;
    /** {@link #stacks} 背后的数据包条目，一一对应；它们带着种类与数量。 */
    private List<GPRecipeStack> entries;
    private final int x;
    private final int y;
    private final List<PagedSlot> slots = new ArrayList<>();

    private final GPStackGrid grid;

    public GPReactionPagedGrid(List<EmiIngredient> stacks, List<GPRecipeStack> entries,
                               int x, int y, @Nullable EmiRecipe chanceContext,
                               WidgetHolder holder) {
        this.stacks = List.copyOf(stacks);
        this.entries = List.copyOf(entries);
        this.x = x;
        this.y = y;
        this.grid = new GPStackGrid(
                GPReactionLayout.COLUMNS,
                GPReactionLayout.pageSize() / GPReactionLayout.COLUMNS);

        // 框必须先注册：EMI 按插入顺序渲染，后加会把框画在物品上面。
        holder.add(new GridFrame());

        for (int index = 0; index < GPReactionLayout.pageSize(); index++) {
            int column = index % GPReactionLayout.COLUMNS;
            int row = index / GPReactionLayout.COLUMNS;
            PagedSlot slot = holder.add(new PagedSlot(
                    this.x + column * GPReactionLayout.SLOT,
                    this.y + row * GPReactionLayout.SLOT));
            slot.drawBack(false);
            // EMI 用「有没有配方上下文」决定概率文案：有就是产物概率，没有是损失概率。
            // 注意不能用 large/output 标记，那会把槽位画成 26px。
            if (chanceContext != null) {
                slot.recipeContext(chanceContext);
            }
            this.slots.add(slot);
        }
        applyPage();
    }

    /** 不改组件、只改内容；结构页的清单会变时用它。 */
    public void setContents(List<EmiIngredient> newStacks, List<GPRecipeStack> newEntries) {
        this.stacks = List.copyOf(newStacks);
        this.entries = List.copyOf(newEntries);
        this.grid.setScrollRow(this.grid.scrollRow(), this.stacks.size());
        applyPage();
    }

    public int scrollRow() {
        return this.grid.scrollRow();
    }

    /** 可见行数，也就是一页的三行。 */
    public int visibleRows() {
        return this.grid.rows();
    }

    public int totalRows() {
        return this.grid.totalRows(this.stacks.size());
    }

    public int maxScrollRow() {
        return this.grid.maxScrollRow(this.stacks.size());
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y,
                GPReactionLayout.GRID_WIDTH + 2 + GPReactionLayout.SCROLLBAR_WIDTH,
                GPReactionLayout.GRID_HEIGHT);
    }

    public Bounds scrollbarBounds() {
        return new Bounds(scrollbarX(), this.y,
                GPReactionLayout.SCROLLBAR_WIDTH, GPReactionLayout.GRID_HEIGHT);
    }

    public boolean fits() {
        return this.stacks.size() <= GPReactionLayout.pageSize();
    }

    public boolean scrollPages(int delta) {
        return scrollRows(delta);
    }

    /** 按行滚动：一格滚轮走一行，列表更长时也保持平滑。 */
    public boolean scrollRows(int delta) {
        if (!this.grid.scrollBy(delta, this.stacks.size())) {
            return false;
        }
        applyPage();
        return true;
    }

    /** 跳到给定组件局部 Y 所在的页；不在轨道上则什么也不做。 */
    public boolean scrollTo(double localX, double localY) {
        if (fits() || !scrollbarBounds().contains((int) localX, (int) localY)) {
            return false;
        }

        double progress = (localY - this.y) / (double) GPReactionLayout.GRID_HEIGHT;
        if (!this.grid.scrollTo(progress, this.stacks.size())) {
            return false;
        }
        applyPage();
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderScrollbar(graphics);
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        return scrollTo(mouseX, mouseY);
    }

    private void renderScrollbar(GuiGraphics graphics) {
        int barX = scrollbarX();
        int barY = this.y;
        int barWidth = GPReactionLayout.SCROLLBAR_WIDTH;
        int barHeight = GPReactionLayout.GRID_HEIGHT;

        graphics.fill(barX, barY, barX + barWidth, barY + barHeight, TRACK_BORDER_COLOUR);
        graphics.fill(barX + 1, barY + 1, barX + barWidth - 1, barY + barHeight - 1, TRACK_COLOUR);

        int innerHeight = barHeight - 2;
        int rows = Math.max(totalRows(), visibleRows());
        int markerHeight = Math.clamp(Math.round(innerHeight * (float) visibleRows() / (float) rows),
                MARKER_MIN_HEIGHT, innerHeight);
        int travel = innerHeight - markerHeight;
        int markerY = barY + 1 + (maxScrollRow() <= 0
                ? 0
                : Math.round(travel * (float) this.grid.scrollRow() / (float) maxScrollRow()));

        graphics.fill(barX + 2, markerY, barX + barWidth - 2, markerY + markerHeight,
                MARKER_COLOUR);
    }

    private int scrollbarX() {
        return this.x + GPReactionLayout.GRID_WIDTH + 2;
    }

    private void applyPage() {
        int start = this.grid.windowStart();
        for (int index = 0; index < this.slots.size(); index++) {
            int stackIndex = start + index;
            boolean present = stackIndex < this.stacks.size();
            this.slots.get(index).setContent(
                    present ? this.stacks.get(stackIndex) : EmiStack.EMPTY,
                    present ? this.entries.get(stackIndex) : null,
                    present);
        }
    }

    /** 整个网格背后的一个框；比九个独立槽框更像「一列东西」。 */
    private final class GridFrame extends Widget {

        private GridFrame() {
        }

        @Override
        public Bounds getBounds() {
            return new Bounds(GPReactionPagedGrid.this.x, GPReactionPagedGrid.this.y,
                    GPReactionLayout.GRID_WIDTH, GPReactionLayout.GRID_HEIGHT);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int left = GPReactionPagedGrid.this.x;
            int top = GPReactionPagedGrid.this.y;
            int right = left + GPReactionLayout.GRID_WIDTH;
            int bottom = top + GPReactionLayout.GRID_HEIGHT;

            graphics.fill(left, top, right, bottom, FRAME_FILL_COLOUR);
            graphics.fill(left, top, right, top + 1, FRAME_BORDER_COLOUR);
            graphics.fill(left, bottom - 1, right, bottom, FRAME_BORDER_COLOUR);
            graphics.fill(left, top, left + 1, bottom, FRAME_BORDER_COLOUR);
            graphics.fill(right - 1, top, right, bottom, FRAME_BORDER_COLOUR);
        }
    }

    /** 内容随翻页改变的槽位。 */
    private static final class PagedSlot extends SlotWidget {

        private EmiIngredient content = EmiStack.EMPTY;
        private GPRecipeStack entry;
        private boolean present;

        private PagedSlot(int x, int y) {
            super(EmiStack.EMPTY, x, y);
        }

        private void setContent(EmiIngredient content, @Nullable GPRecipeStack entry,
                                boolean present) {
            this.content = content;
            this.entry = entry;
            this.present = present;
        }

        /** 空槽不参与悬停、R/U 与 tooltip，和配方页的空槽一致。 */
        @Override
        public Bounds getBounds() {
            return this.present ? super.getBounds() : Bounds.EMPTY;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (this.present) {
                // EMI 原生槽位默认在剔除开启的 GUI 状态下绘制；场景渲染会临时关掉剔除，
                // 这里显式恢复，资源包给方块加的反向第二层才不会翻到正面盖住底层。
                RenderSystem.enableCull();
                super.render(graphics, mouseX, mouseY, delta);
            }
        }

        @Override
        public EmiIngredient getStack() {
            return this.content;
        }

        /** 物品图标自己画，数量留给统一的缩放角标，避免 EMI 的原生数字伸出槽位。 */
        @Override
        public void drawStack(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (!this.present || this.entry == null
                    || this.entry.kind() != GPRecipeStackKind.ITEM) {
                super.drawStack(graphics, mouseX, mouseY, delta);
                return;
            }
            ItemStack item = this.entry.toItemStack();
            if (item.isEmpty()) {
                return;
            }
            var bounds = getBounds();
            int x = bounds.x() + Math.max(0, (bounds.width() - 16) / 2);
            int y = bounds.y() + Math.max(0, (bounds.height() - 16) / 2);
            graphics.renderItem(item, x, y);
            graphics.renderItemDecorations(Minecraft.getInstance().font,
                    item.copyWithCount(1), x, y);
        }

        /**
         * 给 EMI 自己不标数量的种类补上数量；物品也改走这里，以便四位以上时缩小。
         *
         * <p>EMI 只给物品画数量；流体、化学品与 AE 只画图标。要素是本模组自己的栈，也不标。
         * 文本走端口共用的格式化器，所以同一个数量在配方页与端口窗口里长得一样。</p>
         */
        @Override
        public void drawOverlay(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (!this.present) {
                return;
            }
            super.drawOverlay(graphics, mouseX, mouseY, delta);

            GPRecipeStack stack = this.entry;
            if (stack == null || stack.amount() <= 1) {
                return;
            }

            GPStackCell.drawAmount(
                    graphics, Minecraft.getInstance().font, stack,
                    getBounds().x() + Math.max(0, (getBounds().width() - 16) / 2),
                    getBounds().y() + Math.max(0, (getBounds().height() - 16) / 2));
        }
    }
}
