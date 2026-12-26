package net.fodoth.skina.goldenparadigm.compat.jei.structure;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackCell;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackGrid;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureSceneRenderer;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 结构页的全部 JEI 组件。
 *
 * <p>JEI 的槽位内容在配方布局建好后不能换，而结构页的材料表、候选栏与等级都会随点击变化，
 * 所以这些列表自己画、自己处理输入；悬停提示仍通过 {@link IRecipeWidget#getTooltip} 交给 JEI 渲染。
 * 页面的几何与 EMI 页逐像素一致。</p>
 */
@SuppressWarnings("SameParameterValue")
final class GPStructureJeiWidgets {

    private GPStructureJeiWidgets() {
    }

    /** 双色外框，和 EMI 页的 PaneFrame/GridFrame 同色。 */
    static void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF8B8B8B);
        graphics.fill(x, y, x + width, y + 1, 0xFF373737);
        graphics.fill(x, y + height - 1, x + width, y + height, 0xFF373737);
        graphics.fill(x, y, x + 1, y + height, 0xFF373737);
        graphics.fill(x + width - 1, y, x + width, y + height, 0xFF373737);
    }

    static void item(GuiGraphics graphics, ItemStack stack, int x, int y) {
        // 场景渲染会临时关闭剔除；JEI 原生槽位同样是在剔除开启的 GUI 状态下画物品栈的。
        RenderSystem.enableCull();
        graphics.renderItem(stack, x, y);
        // 数量由统一角标绘制，避免 JEI 自带的四位数字伸出槽位。
        graphics.renderItemDecorations(Minecraft.getInstance().font,
                stack.copyWithCount(1), x, y);
        if (stack.getCount() > 1) {
            GPStackCell.drawItemAmount(graphics, Minecraft.getInstance().font,
                    stack.getCount(), x, y);
        }
    }

    static void itemTooltip(ITooltipBuilder tooltip, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        tooltip.addAll(stack.getTooltipLines(Item.TooltipContext.EMPTY,
                Minecraft.getInstance().player, TooltipFlag.NORMAL));
    }

    /** 竖条滚动条，和 EMI 页的候选栏/材料网格同一套画法。 */
    static void scrollbar(GuiGraphics graphics, int x, int y, int height,
                          int total, int page, int offset, int minThumb) {
        if (total <= page || page <= 0) {
            return;
        }
        graphics.fill(x, y, x + 1, y + height, 0xFF373737);
        int thumb = Math.max(minThumb, height * page / total);
        int travel = height - thumb;
        int maxScroll = total - page;
        int thumbY = y + travel * offset / maxScroll;
        graphics.fill(x, thumbY, x + 1, thumbY + thumb, 0xFFC6C6C6);
    }

    /**
     * 场景：绘制交给共用渲染器，输入由 {@link Input} 按页坐标分发。
     */
        record Scene(GPStructureJeiRecipe recipe) implements IRecipeWidget {

        @Override
            public @NotNull ScreenPosition getPosition() {
                return new ScreenPosition(0, GPStructureJeiRecipe.TITLE_HEIGHT);
            }

            @Override
            public void drawWidget(@NotNull GuiGraphics graphics, double mouseX, double mouseY) {
                GPStructureSceneRenderer.render(graphics, 0, 0,
                        GPStructureJeiRecipe.SCENE_WIDTH, GPStructureJeiRecipe.SCENE_HEIGHT,
                        this.recipe.model(), this.recipe.title(), this.recipe.camera(),
                        this.recipe.selected(), (int) mouseX, (int) mouseY);
            }
        }

    /**
     * 右侧方块选择器：第一级是机壳/端口家族，点开家族后第二级向左展开在场景上方。
     * 行为按 EMI 的 {@code GPStructureCandidateColumn} 逐条移植。
     */
    static final class Candidates implements IRecipeWidget {

        private static final GPPortKind[] FAMILY_KINDS = {
                GPPortKind.ITEM, GPPortKind.FLUID, GPPortKind.ENERGY, GPPortKind.CHEMICAL,
                GPPortKind.ESSENTIA, GPPortKind.GENERAL};

        private final GPStructureJeiRecipe recipe;

        private List<ItemStack> accepted = List.of();
        private List<ItemStack> casings = List.of();
        private List<ItemStack> families = List.of();
        private List<ItemStack> members = List.of();

        @Nullable
        private BlockPos lastSelected;
        @Nullable
        private String openFamily;

        private int scroll;
        private int secondScroll;

        Candidates(GPStructureJeiRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public @NotNull ScreenPosition getPosition() {
            return new ScreenPosition(GPStructureJeiRecipe.CANDIDATE_X,
                    GPStructureJeiRecipe.TITLE_HEIGHT);
        }

        @Override
        public ScreenRectangle getScreenRectangle() {
            return new ScreenRectangle(GPStructureJeiRecipe.CANDIDATE_SECOND_X,
                    GPStructureJeiRecipe.TITLE_HEIGHT,
                    GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH
                            + GPStructureJeiRecipe.CANDIDATE_WIDTH,
                    GPStructureJeiRecipe.SCENE_HEIGHT);
        }

        private void sync() {
            BlockPos selected = this.recipe.selected();
            List<ItemStack> now = this.recipe.candidates();
            if (selected == null) {
                this.accepted = List.of();
                this.casings = List.of();
                this.families = List.of();
            } else if (!now.equals(this.accepted) || !selected.equals(this.lastSelected)) {
                this.accepted = List.copyOf(now);
                List<ItemStack> shells = new ArrayList<>();
                for (ItemStack stack : this.accepted) {
                    if (isFixed(stack)) {
                        shells.add(stack);
                    }
                }
                this.casings = List.copyOf(shells);

                List<ItemStack> groups = new ArrayList<>();
                // 固定候选第一条占着最上面一行（不滚动），其余候选（例如楼梯/台阶变种）
                // 并入一级滚动列表，玩家才能从中挑选。
                if (shells.size() > 1) {
                    groups.addAll(shells.subList(1, shells.size()));
                }
                for (GPPortKind kind : FAMILY_KINDS) {
                    for (GPPortMode mode : GPPortMode.values()) {
                        if (!acceptsFamily(kind, mode)) {
                            continue;
                        }
                        ItemStack placeholder = placeholderFor(kind, mode);
                        if (!placeholder.isEmpty()) {
                            groups.add(placeholder);
                        }
                    }
                }
                this.families = List.copyOf(groups);
                this.scroll = 0;
                this.openFamily = null;
                this.members = List.of();
                this.secondScroll = 0;
            }
            this.lastSelected = selected;
        }

        private boolean active() {
            return !this.accepted.isEmpty();
        }

        private int firstRows() {
            return Math.max(1, GPStructureJeiRecipe.SCENE_HEIGHT
                    / GPStructureJeiRecipe.CANDIDATE_ROW_HEIGHT);
        }

        private int secondVisibleRows() {
            return Math.max(1, (GPStructureJeiRecipe.SCENE_HEIGHT - 1)
                    / GPStructureJeiRecipe.CANDIDATE_SECOND_ROW_HEIGHT);
        }

        private int firstPageRows() {
            return this.recipe.flatCandidates() ? firstRows() : firstRows() - 1;
        }

        private int firstTotal() {
            return this.recipe.flatCandidates() ? this.accepted.size() : this.families.size();
        }

        @Override
        public void drawWidget(@NotNull GuiGraphics graphics, double mouseX, double mouseY) {
            sync();
            frame(graphics, 0, 0, GPStructureJeiRecipe.CANDIDATE_WIDTH,
                    GPStructureJeiRecipe.SCENE_HEIGHT);
            if (!active()) {
                return;
            }

            for (int row = 0; row < this.firstRows(); row++) {
                ItemStack content = firstContent(row);
                if (content.isEmpty()) {
                    continue;
                }
                int y = 1 + row * GPStructureJeiRecipe.CANDIDATE_ROW_HEIGHT;
                item(graphics, content, 1, y);
                if (row > 0 && isPlaceholder(content)) {
                    graphics.pose().pushPose();
                    graphics.pose().translate(0.0F, 0.0F, 250.0F);
                    graphics.drawString(Minecraft.getInstance().font, "+",
                            13, y + 9, 0xFFFFFFFF, true);
                    graphics.pose().popPose();
                }
            }
            scrollbar(graphics, GPStructureJeiRecipe.CANDIDATE_WIDTH - 1, 0,
                    GPStructureJeiRecipe.SCENE_HEIGHT, firstTotal(),
                    firstPageRows(), this.scroll, 10);

            if (this.openFamily == null) {
                return;
            }
            frame(graphics, -GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH, 0,
                    GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH,
                    GPStructureJeiRecipe.SCENE_HEIGHT);
            int start = this.secondScroll
                    * GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS;
            int capacity = GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                    * secondVisibleRows();
            for (int index = 0; index < capacity; index++) {
                int portIndex = start + index;
                if (portIndex >= this.members.size()) {
                    break;
                }
                int column = index % GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS;
                int row = index / GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS;
                item(graphics, this.members.get(portIndex),
                        -GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH + 1
                                + column * GPStructureJeiRecipe.CANDIDATE_SECOND_SLOT,
                        1 + row * GPStructureJeiRecipe.CANDIDATE_SECOND_ROW_HEIGHT);
            }
            scrollbar(graphics, -1, 0, GPStructureJeiRecipe.SCENE_HEIGHT,
                    this.members.size(), capacity, this.secondScroll, 10);
        }

        @Override
        public void getTooltip(@NotNull ITooltipBuilder tooltip, double mouseX, double mouseY) {
            itemTooltip(tooltip, itemAtLocal((int) mouseX, (int) mouseY));
        }

        /** 页坐标下的候选方块，供 R/U 跳转使用。 */
        ItemStack itemAtPage(int pageX, int pageY) {
            return itemAtLocal(pageX - GPStructureJeiRecipe.CANDIDATE_X,
                    pageY - GPStructureJeiRecipe.TITLE_HEIGHT);
        }

        private ItemStack itemAtLocal(int x, int y) {
            sync();
            if (!active()) {
                return ItemStack.EMPTY;
            }
            if (this.openFamily != null && secondContains(x, y)) {
                int column = (x - secondSlotLeft()) / GPStructureJeiRecipe.CANDIDATE_SECOND_SLOT;
                int row = (y - 1) / GPStructureJeiRecipe.CANDIDATE_SECOND_ROW_HEIGHT;
                if (column < 0 || column >= GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                        || row < 0 || row >= secondVisibleRows()) {
                    return ItemStack.EMPTY;
                }
                int index = this.secondScroll
                        * GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                        + row * GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS + column;
                return index < this.members.size()
                        ? this.members.get(index) : ItemStack.EMPTY;
            }
            if (x < 0 || x >= GPStructureJeiRecipe.CANDIDATE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT) {
                return ItemStack.EMPTY;
            }
            int row = (y - 1) / GPStructureJeiRecipe.CANDIDATE_ROW_HEIGHT;
            return row < this.firstRows()
                    ? firstContent(row) : ItemStack.EMPTY;
        }

        /**
         * 页坐标的点击。
         *
         * @return 是否消费
         */
        boolean clicked(int pageX, int pageY, int button) {
            sync();
            if (button != 0) {
                return false;
            }
            int x = pageX - GPStructureJeiRecipe.CANDIDATE_X;
            int y = pageY - GPStructureJeiRecipe.TITLE_HEIGHT;
            if (this.openFamily != null && secondContains(x, y)) {
                // 整个二级面板都吃点击，哪怕点在空格子上，也不能穿透成场景拾取。
                clickSecond(x, y);
                return true;
            }
            if (x < 0 || x >= GPStructureJeiRecipe.CANDIDATE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT) {
                this.openFamily = null;
                this.members = List.of();
                return false;
            }
            int row = (y - 1) / GPStructureJeiRecipe.CANDIDATE_ROW_HEIGHT;
            return clickFirst(row);
        }

        boolean scrolled(int pageX, int pageY, double amount) {
            sync();
            if (amount == 0.0) {
                return false;
            }
            int x = pageX - GPStructureJeiRecipe.CANDIDATE_X;
            int y = pageY - GPStructureJeiRecipe.TITLE_HEIGHT;
            if (this.openFamily != null && secondContains(x, y)) {
                int max = Math.max(0,
                        (this.members.size()
                                + GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS - 1)
                                / GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                                - secondVisibleRows());
                this.secondScroll = Mth.clamp(this.secondScroll
                        - (int) Math.signum(amount), 0, max);
                return true;
            }
            if (x < 0 || x >= GPStructureJeiRecipe.CANDIDATE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT) {
                return false;
            }
            int max = Math.max(0, firstTotal() - firstPageRows());
            this.scroll = Mth.clamp(this.scroll - (int) Math.signum(amount), 0, max);
            return true;
        }

        private boolean clickFirst(int row) {
            if (row < 0 || row >= this.firstRows()) {
                return false;
            }
            ItemStack stack = firstContent(row);
            if (stack.isEmpty()) {
                return false;
            }
            if (isPlaceholder(stack)) {
                String key = familyKey(stack);
                if (key.equals(this.openFamily)) {
                    this.openFamily = null;
                    this.members = List.of();
                } else {
                    this.openFamily = key;
                    this.members = portsOf(stack);
                    this.secondScroll = 0;
                }
                return true;
            }
            pick(stack);
            return true;
        }

        private ItemStack firstContent(int row) {
            if (this.recipe.flatCandidates()) {
                int index = this.scroll + row;
                return index >= 0 && index < this.accepted.size()
                        ? this.accepted.get(index) : ItemStack.EMPTY;
            }
            if (row == 0) {
                return this.casings.isEmpty() ? ItemStack.EMPTY : this.casings.getFirst();
            }
            int index = this.scroll + row - 1;
            return index >= 0 && index < this.families.size()
                    ? this.families.get(index) : ItemStack.EMPTY;
        }

        private void clickSecond(int x, int y) {
            int column = (x - secondSlotLeft()) / GPStructureJeiRecipe.CANDIDATE_SECOND_SLOT;
            int row = (y - 1) / GPStructureJeiRecipe.CANDIDATE_SECOND_ROW_HEIGHT;
            if (column < 0 || column >= GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                    || row < 0 || row >= secondVisibleRows()) {
                return;
            }
            int index = this.secondScroll * GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS
                    + row * GPStructureJeiRecipe.CANDIDATE_SECOND_COLUMNS + column;
            if (index < 0 || index >= this.members.size()) {
                return;
            }
            pick(this.members.get(index));
        }

        private int secondSlotLeft() {
            return -GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH + 1;
        }

        private boolean secondContains(int x, int y) {
            return x >= -GPStructureJeiRecipe.CANDIDATE_SECOND_WIDTH && x < 0
                    && y >= 0 && y < GPStructureJeiRecipe.SCENE_HEIGHT;
        }

        private void pick(ItemStack stack) {
            if (stack.getItem() instanceof BlockItem item) {
                this.recipe.replaceSelected(item.getBlock());
            }
        }

        private List<ItemStack> portsOf(ItemStack placeholder) {
            String key = familyKey(placeholder);
            List<ItemStack> ports = new ArrayList<>();
            for (ItemStack stack : this.accepted) {
                if (stack.getItem() instanceof BlockItem item
                        && item.getBlock() instanceof AbstractGPPortBlock port) {
                    if (familyId(port.kind(), port.mode()).equals(key)) {
                        ports.add(stack);
                    }
                }
            }
            return ports;
        }

        private boolean acceptsFamily(GPPortKind kind, GPPortMode mode) {
            for (ItemStack stack : this.accepted) {
                if (stack.getItem() instanceof BlockItem item
                        && item.getBlock() instanceof AbstractGPPortBlock port
                        && port.kind() == kind && port.mode() == mode) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isFixed(ItemStack stack) {
            if (!(stack.getItem() instanceof BlockItem item)) {
                return false;
            }
            return !(item.getBlock() instanceof AbstractGPPortBlock)
                    && !isPlaceholder(stack);
        }

        private static boolean isPlaceholder(ItemStack stack) {
            if (!(stack.getItem() instanceof BlockItem item)) {
                return false;
            }
            return BuiltInRegistries.BLOCK.getKey(item.getBlock()).getPath()
                    .startsWith("port_placeholder_");
        }

        private static ItemStack placeholderFor(GPPortKind kind, GPPortMode mode) {
            var item = GPItems.CASING_ITEMS.get(
                    "port_placeholder_" + familyId(kind, mode));
            return item == null ? ItemStack.EMPTY : new ItemStack(item.get());
        }

        private static String familyKey(ItemStack placeholder) {
            String id = BuiltInRegistries.BLOCK.getKey(
                    ((BlockItem) placeholder.getItem()).getBlock()).getPath();
            return id.substring("port_placeholder_".length());
        }

        private static String familyId(GPPortKind kind, GPPortMode mode) {
            return kind.name().toLowerCase(Locale.ROOT) + "_"
                    + mode.name().toLowerCase(Locale.ROOT);
        }
    }

    /** 左下角的材料表：3×3 分页 + 自己的滚动条。 */
    static final class Materials implements IRecipeWidget {

        /** 一行滚轮折合一页；JEI 的滚动增量可能不是整数。 */
        private static final double ROWS_PER_SCROLL = 1.0D;

        private final GPStructureJeiRecipe recipe;
        private final GPStackGrid grid = new GPStackGrid(
                GPStructureJeiRecipe.MATERIAL_COLUMNS,
                GPStructureJeiRecipe.MATERIAL_ROWS);

        private List<GPStructureModel.Ingredient> shown = List.of();
        private double scrollAccumulator;

        Materials(GPStructureJeiRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public @NotNull ScreenPosition getPosition() {
            return new ScreenPosition(0, GPStructureJeiRecipe.GRID_Y);
        }

        @Override
        public ScreenRectangle getScreenRectangle() {
            return new ScreenRectangle(0, GPStructureJeiRecipe.GRID_Y,
                    gridWidth() + 2 + GPStructureJeiRecipe.MATERIAL_SCROLLBAR_WIDTH,
                    GPStructureJeiRecipe.GRID_HEIGHT);
        }

        private static int gridWidth() {
            return GPStructureJeiRecipe.MATERIAL_COLUMNS
                    * GPStructureJeiRecipe.MATERIAL_SLOT;
        }

        private static int gridHeight() {
            return GPStructureJeiRecipe.MATERIAL_ROWS
                    * GPStructureJeiRecipe.MATERIAL_SLOT;
        }

        private void sync() {
            List<GPStructureModel.Ingredient> now = this.recipe.ingredients();
            if (!now.equals(this.shown)) {
                this.shown = now;
                this.grid.setScrollRow(this.grid.scrollRow(), now.size());
            }
        }

        @Override
        public void drawWidget(@NotNull GuiGraphics graphics, double mouseX, double mouseY) {
            sync();
            frame(graphics, 0, 0, gridWidth(), gridHeight());
            int start = this.grid.windowStart();
            for (int index = 0; index < this.grid.pageSize(); index++) {
                int stackIndex = start + index;
                if (stackIndex >= this.shown.size()) {
                    break;
                }
                int column = index % GPStructureJeiRecipe.MATERIAL_COLUMNS;
                int row = index / GPStructureJeiRecipe.MATERIAL_COLUMNS;
                item(graphics, displayed(this.shown.get(stackIndex)),
                        column * GPStructureJeiRecipe.MATERIAL_SLOT + 1,
                        row * GPStructureJeiRecipe.MATERIAL_SLOT + 1);
            }
            drawScrollbar(graphics);
        }

        /** 材料表画的是“这一格要多少个”，所以绘制与 tooltip 都用带数量的栈。 */
        private static ItemStack displayed(GPStructureModel.Ingredient ingredient) {
            return ingredient.display().copyWithCount(
                    ingredient.count());
        }

        private void drawScrollbar(GuiGraphics graphics) {
            int barX = gridWidth() + 2;
            int width = GPStructureJeiRecipe.MATERIAL_SCROLLBAR_WIDTH;
            int height = gridHeight();
            graphics.fill(barX, 0, barX + width, height, 0xFF8B8B8B);
            graphics.fill(barX + 1, 1, barX + width - 1, height - 1, 0xFF373737);

            int innerHeight = height - 2;
            int rows = Math.max(this.grid.totalRows(this.shown.size()), this.grid.rows());
            int markerHeight = Math.clamp(
                    Math.round(innerHeight * (float) this.grid.rows() / (float) rows),
                    14, innerHeight);
            int travel = innerHeight - markerHeight;
            int maxScroll = this.grid.maxScrollRow(this.shown.size());
            int markerY = 1 + (maxScroll <= 0
                    ? 0
                    : Math.round(travel * (float) this.grid.scrollRow() / (float) maxScroll));
            graphics.fill(barX + 2, markerY, barX + width - 2, markerY + markerHeight,
                    0xFFC6C6C6);
        }

        @Override
        public void getTooltip(@NotNull ITooltipBuilder tooltip, double mouseX, double mouseY) {
            itemTooltip(tooltip, itemAtLocal((int) mouseX, (int) mouseY));
        }

        /** 页坐标下的材料，供 R/U 跳转使用。 */
        ItemStack itemAtPage(int pageX, int pageY) {
            return itemAtLocal(pageX, pageY - GPStructureJeiRecipe.GRID_Y);
        }

        private ItemStack itemAtLocal(int x, int y) {
            if (x < 0 || x >= gridWidth() || y < 0 || y >= gridHeight()) {
                return ItemStack.EMPTY;
            }
            sync();
            int column = x / GPStructureJeiRecipe.MATERIAL_SLOT;
            int row = y / GPStructureJeiRecipe.MATERIAL_SLOT;
            int index = this.grid.windowStart() + row * GPStructureJeiRecipe.MATERIAL_COLUMNS
                    + column;
            return index < this.shown.size()
                    ? displayed(this.shown.get(index)) : ItemStack.EMPTY;
        }

        boolean clicked(int x, int pageY, int button) {
            if (button != 0) {
                return false;
            }
            int y = pageY - GPStructureJeiRecipe.GRID_Y;
            int barX = gridWidth() + 2;
            if (x < barX || x >= barX + GPStructureJeiRecipe.MATERIAL_SCROLLBAR_WIDTH
                    || y < 0 || y >= gridHeight()) {
                return false;
            }
            double progress = y / (double) gridHeight();
            this.grid.scrollTo(progress, this.shown.size());
            return true;
        }

        boolean dragged(int x, int pageY) {
            int y = pageY - GPStructureJeiRecipe.GRID_Y;
            int barX = gridWidth() + 2;
            if (x < barX || x >= barX + GPStructureJeiRecipe.MATERIAL_SCROLLBAR_WIDTH
                    || y < 0 || y >= gridHeight()) {
                return false;
            }
            double progress = y / (double) gridHeight();
            this.grid.scrollTo(progress, this.shown.size());
            return true;
        }

        /** 滚轮：按行滚动，和 EMI 的累计逻辑一致。 */
        boolean scrolled(int x, int pageY, double amount) {
            int y = pageY - GPStructureJeiRecipe.GRID_Y;
            if (x < 0 || x >= gridWidth()
                    + 2 + GPStructureJeiRecipe.MATERIAL_SCROLLBAR_WIDTH
                    || y < 0 || y >= gridHeight()) {
                return false;
            }
            sync();
            this.scrollAccumulator += amount * ROWS_PER_SCROLL;
            int rows = (int) this.scrollAccumulator;
            this.scrollAccumulator -= rows;
            if (rows != 0) {
                this.grid.scrollBy(-rows, this.shown.size());
            }
            return true;
        }
    }

    /** 底部滑条：层数（含最左「全部」）与等级（多等级才出现）共用。 */
    static final class Slider implements IRecipeWidget {

        private static final int TRACK_HEIGHT = 9;
        private static final int BORDER = 1;
        private static final int MIN_THUMB = 8;
        private static final int LABEL_GAP = 3;
        private static final int LABEL_COLOUR = 0xFF404040;
        private static final int CENTER_COLOUR = 0xFFFFFFFF;

        private final GPStructureJeiRecipe recipe;
        private final boolean layer;

        Slider(GPStructureJeiRecipe recipe, boolean layer) {
            this.recipe = recipe;
            this.layer = layer;
        }

        @Override
        public @NotNull ScreenPosition getPosition() {
            return new ScreenPosition(GPStructureJeiRecipe.SLIDER_X, rowY());
        }

        private int rowY() {
            return this.layer ? GPStructureJeiRecipe.SLIDER_Y
                    : GPStructureJeiRecipe.TIER_SLIDER_Y;
        }

        private int value() {
            return this.layer ? this.recipe.layer() : this.recipe.tier();
        }

        private int count() {
            int count = this.layer ? this.recipe.layerCount() : this.recipe.tierCount();
            return Math.max(1, count);
        }

        private int minValue() {
            return this.layer ? 0 : 1;
        }

        private int maxValue() {
            return count();
        }

        private Component label() {
            return Component.translatable(this.layer
                    ? "gui.goldenparadigm.structure.layer"
                    : "gui.goldenparadigm.structure.tier");
        }

        private Component valueLabel() {
            if (this.layer && value() == 0) {
                return Component.translatable("gui.goldenparadigm.structure.layer.all");
            }
            return Component.translatable("gui.goldenparadigm.structure.value",
                    value(), count());
        }

        private int labelWidth() {
            return Minecraft.getInstance().font.width(label());
        }

        private int trackLeft() {
            return labelWidth() + LABEL_GAP;
        }

        private int trackWidth() {
            return Math.max(MIN_THUMB,
                    GPStructureJeiRecipe.SLIDER_WIDTH - labelWidth() - LABEL_GAP);
        }

        private int trackTop() {
            return (GPStructureJeiRecipe.SLIDER_HEIGHT - TRACK_HEIGHT) / 2;
        }

        private boolean trackContains(int x, int y) {
            int left = trackLeft();
            int top = trackTop();
            return x >= left && x < left + trackWidth()
                    && y >= top && y < top + TRACK_HEIGHT;
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            int left = trackLeft();
            int top = trackTop();
            int right = left + trackWidth();
            int bottom = top + TRACK_HEIGHT;

            graphics.fill(left, top, right, bottom, 0xFF8B8B8B);
            graphics.fill(left + BORDER, top + BORDER, right - BORDER, bottom - BORDER,
                    0xFF373737);

            int innerLeft = left + BORDER;
            int innerWidth = trackWidth() - BORDER * 2;
            int options = maxValue() - minValue() + 1;
            int thumb = Math.max(MIN_THUMB, innerWidth / Math.max(1, options));
            int travel = innerWidth - thumb;
            int span = Math.max(1, maxValue() - minValue());
            int offset = Math.round(travel * (value() - minValue()) / (float) span);
            graphics.fill(innerLeft + offset, top + BORDER + 1,
                    innerLeft + offset + thumb, bottom - BORDER - 1, 0xFFC6C6C6);

            var font = Minecraft.getInstance().font;
            graphics.drawString(font, label(), 0,
                    top + (TRACK_HEIGHT - 8) / 2, LABEL_COLOUR, false);
            Component center = valueLabel();
            graphics.drawString(font, center, left + (trackWidth() - font.width(center)) / 2,
                    top + (TRACK_HEIGHT - 8) / 2, CENTER_COLOUR, true);
        }

        boolean clicked(int pageX, int pageY) {
            return pickAtPage(pageX, pageY);
        }

        boolean pickAtPage(int pageX, int pageY) {
            return pickAt(pageX - GPStructureJeiRecipe.SLIDER_X, pageY - rowY());
        }

        boolean pickAt(int x, int y) {
            if (!trackContains(x, y)) {
                return false;
            }
            int innerLeft = trackLeft() + BORDER;
            int innerWidth = Math.max(1, trackWidth() - BORDER * 2);
            double progress = (x - innerLeft) / (double) innerWidth;
            int span = Math.max(1, maxValue() - minValue());
            int wanted = minValue()
                    + (int) Math.round(Math.clamp(progress, 0.0, 1.0) * span);
            wanted = Mth.clamp(wanted, minValue(), maxValue());
            apply(wanted);
            return true;
        }

        boolean scrolled(int pageX, int pageY, double amount) {
            if (amount == 0.0) {
                return false;
            }
            int x = pageX - GPStructureJeiRecipe.SLIDER_X;
            int y = pageY - rowY();
            if (!trackContains(x, y)) {
                return false;
            }
            int wanted = Mth.clamp(value() - (int) Math.signum(amount),
                    minValue(), maxValue());
            apply(wanted);
            return true;
        }

        private void apply(int wanted) {
            if (wanted == value()) {
                return;
            }
            if (this.layer) {
                this.recipe.setLayer(wanted);
            } else {
                this.recipe.setTier(wanted);
            }
        }
    }

    /** 右下角的小按钮（重设 / 拷贝至投影仪）。 */
    static final class SmallButton implements IRecipeWidget {

        private final int x;
        private final int y;
        private final Component label;
        private final Component tooltip;
        private final Runnable action;

        SmallButton(int x, int y, String label, String tooltipKey, Runnable action) {
            this.x = x;
            this.y = y;
            this.label = Component.literal(label);
            this.tooltip = Component.translatable(tooltipKey);
            this.action = action;
        }

        @Override
        public @NotNull ScreenPosition getPosition() {
            return new ScreenPosition(this.x, this.y);
        }

        @Override
        public ScreenRectangle getScreenRectangle() {
            return new ScreenRectangle(this.x, this.y,
                    GPStructureJeiRecipe.RESET_SIZE, GPStructureJeiRecipe.RESET_SIZE);
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            int size = GPStructureJeiRecipe.RESET_SIZE;
            boolean hovered = mouseX >= 0 && mouseX < size && mouseY >= 0 && mouseY < size;
            graphics.fill(0, 0, size, size, hovered ? 0xFF6E6E6E : 0xFF565656);
            graphics.fill(0, 0, size, 1, 0xFF2B2B2B);
            graphics.fill(0, size - 1, size, size, 0xFF2B2B2B);
            graphics.fill(0, 0, 1, size, 0xFF2B2B2B);
            graphics.fill(size - 1, 0, size, size, 0xFF2B2B2B);
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, this.label, (size - font.width(this.label)) / 2, 2,
                    0xFFFFFFFF, false);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
            tooltip.add(this.tooltip);
        }

        boolean clicked(int pageX, int pageY, int button) {
            int x = pageX - this.x;
            int y = pageY - this.y;
            if (button != 0 || x < 0 || y < 0
                    || x >= GPStructureJeiRecipe.RESET_SIZE
                    || y >= GPStructureJeiRecipe.RESET_SIZE) {
                return false;
            }
            this.action.run();
            return true;
        }
    }

    /** 页级输入分发：顺序与 EMI 的 mixin 一致。 */
    static final class Input implements IJeiGuiEventListener {

        private final Scene scene;
        private final Candidates candidates;
        private final Materials materials;
        private final Slider layerSlider;
        @Nullable
        private final Slider tierSlider;
        private final SmallButton copy;
        private final SmallButton reset;

        Input(Scene scene, Candidates candidates, Materials materials,
              Slider layerSlider, @Nullable Slider tierSlider,
              SmallButton copy, SmallButton reset) {
            this.scene = scene;
            this.candidates = candidates;
            this.materials = materials;
            this.layerSlider = layerSlider;
            this.tierSlider = tierSlider;
            this.copy = copy;
            this.reset = reset;
        }

        @Override
        public @NotNull ScreenRectangle getArea() {
            return new ScreenRectangle(0, 0,
                    GPStructureJeiRecipe.WIDTH, GPStructureJeiRecipe.HEIGHT);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int x = (int) mouseX;
            int y = (int) mouseY;
            // 候选栏优先：二级列表展开时压着场景，点它的物品不能穿透成一次场景拾取。
            if (this.candidates.clicked(x, y, button)) {
                return true;
            }
            if (this.copy.clicked(x, y, button)) {
                return true;
            }
            if (this.reset.clicked(x, y, button)) {
                return true;
            }
            if (sceneClicked(x, y, button)) {
                return true;
            }
            if (this.layerSlider.clicked(x, y)) {
                return true;
            }
            return this.tierSlider != null && this.tierSlider.clicked(x, y);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button,
                                    double dragX, double dragY) {
            int x = (int) mouseX;
            int y = (int) mouseY;
            if (sceneDragged(x, y, button, dragX, dragY)) {
                return true;
            }
            if (this.layerSlider.pickAtPage(x, y)) {
                return true;
            }
            if (this.tierSlider != null && this.tierSlider.pickAtPage(x, y)) {
                return true;
            }
            return this.materials.dragged(x, y);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY,
                                     double scrollX, double scrollY) {
            if (scrollY == 0.0) {
                return false;
            }
            int x = (int) mouseX;
            int y = (int) mouseY;
            if (this.candidates.scrolled(x, y, scrollY)) {
                return true;
            }
            if (this.layerSlider.scrolled(x, y, scrollY)) {
                return true;
            }
            if (this.tierSlider != null && this.tierSlider.scrolled(x, y, scrollY)) {
                return true;
            }
            if (sceneScrolled(x, y, scrollY)) {
                return true;
            }
            if (this.materials.scrolled(x, y, scrollY)) {
                return true;
            }
            // 即便指针没落在具体控件上，也吃掉事件：结构页不应因为滚轮而换配方。
            return x >= 0 && x < GPStructureJeiRecipe.WIDTH
                    && y >= 0 && y < GPStructureJeiRecipe.HEIGHT;
        }

        @Override
        public boolean keyPressed(double mouseX, double mouseY, int keyCode, int scanCode,
                                  int modifiers) {
            int x = (int) mouseX;
            int y = (int) mouseY;
            ItemStack hovered = this.candidates.itemAtPage(x, y);
            if (hovered.isEmpty()) {
                hovered = this.materials.itemAtPage(x, y);
            }
            if (hovered.isEmpty()) {
                return false;
            }
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            return GPStructureJeiLookup.show(hovered, false, key)
                    || GPStructureJeiLookup.show(hovered, true, key);
        }

        private boolean sceneClicked(int pageX, int pageY, int button) {
            int y = pageY - GPStructureJeiRecipe.TITLE_HEIGHT;
            if (button != 0 || pageX < 0 || pageX >= GPStructureJeiRecipe.SCENE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT
                    || this.scene.recipe.clicksIgnored()) {
                return false;
            }
            GPStructureModel model = this.scene.recipe.model();
            if (model == null) {
                return false;
            }
            BlockPos best = GPStructureSceneRenderer.pick(model, 0, 0,
                    GPStructureJeiRecipe.SCENE_WIDTH, GPStructureJeiRecipe.SCENE_HEIGHT,
                    this.scene.recipe.camera(), pageX, y);
            if (best == null) {
                return false;
            }
            this.scene.recipe.select(best);
            return true;
        }

        private boolean sceneDragged(int pageX, int pageY, int button,
                                     double dragX, double dragY) {
            int y = pageY - GPStructureJeiRecipe.TITLE_HEIGHT;
            if (pageX < 0 || pageX >= GPStructureJeiRecipe.SCENE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT) {
                return false;
            }
            var camera = this.scene.recipe.camera();
            if (button == 1) {
                camera.panX = Mth.clamp(camera.panX + (float) dragX,
                        -GPStructureJeiRecipe.SCENE_WIDTH * 0.5F,
                        GPStructureJeiRecipe.SCENE_WIDTH * 0.5F);
                camera.panY = Mth.clamp(camera.panY + (float) dragY,
                        -GPStructureJeiRecipe.SCENE_HEIGHT * 0.5F,
                        GPStructureJeiRecipe.SCENE_HEIGHT * 0.5F);
                return true;
            }
            if (button != 0) {
                return false;
            }
            camera.yaw += (float) dragX * 0.8F;
            camera.pitch = Mth.clamp(camera.pitch - (float) dragY * 0.8F,
                    -80.0F, 80.0F);
            return true;
        }

        private boolean sceneScrolled(int pageX, int pageY, double amount) {
            int y = pageY - GPStructureJeiRecipe.TITLE_HEIGHT;
            if (pageX < 0 || pageX >= GPStructureJeiRecipe.SCENE_WIDTH
                    || y < 0 || y >= GPStructureJeiRecipe.SCENE_HEIGHT) {
                return false;
            }
            var camera = this.scene.recipe.camera();
            camera.zoom = Mth.clamp(
                    camera.zoom * (float) Math.pow(1.15, amount), 0.4F, 2.0F);
            return true;
        }
    }
}
