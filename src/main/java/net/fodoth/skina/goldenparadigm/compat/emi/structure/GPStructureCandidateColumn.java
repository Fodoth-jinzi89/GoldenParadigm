package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * 结构页右侧的方块选择器，完全对齐主项目的两级行为：
 *
 * <p>第一级最上面一行是机壳（固定不滚动），随后每个端口家族用一个<b>占位方块</b>作为图标。
 * 点开占位块后，第二级在场景上方列出该家族的真实端口（3 列 × 7 行，17px 行距）。</p>
 */
public class GPStructureCandidateColumn extends Widget {

    private static final int ROW_HEIGHT = 18;
    public static final int WIDTH = 20;

    private static final int SECOND_COLUMNS = 3;
    public static final int SECOND_WIDTH = 3 * (WIDTH - 2) - 2;
    /** 第二级的列距：边框内 48px 分三列，正好 16。 */
    private static final int SECOND_SLOT = (SECOND_WIDTH - 2) / SECOND_COLUMNS;
    private static final int SECOND_ROW_HEIGHT = 17;

    /** 家族顺序，和主项目一致：先物品，再流体、能量、化学品、源质、通用。 */
    private static final GPPortKind[] FAMILY_KINDS = {
            GPPortKind.ITEM, GPPortKind.FLUID, GPPortKind.ENERGY, GPPortKind.CHEMICAL,
            GPPortKind.ESSENTIA, GPPortKind.GENERAL};

    private final int x;
    private final int y;
    private final int height;

    private List<ItemStack> accepted = List.of();
    private List<ItemStack> casings = List.of();
    private List<ItemStack> families = List.of();
    private List<ItemStack> members = List.of();
    private List<ItemStack> flatEntries = List.of();
    private boolean flat;

    @Nullable
    private String openFamily;

    private int scroll;
    private int secondScroll;

    private final List<PinnedSlot> firstSlots = new ArrayList<>();
    private final List<PinnedSlot> secondSlots = new ArrayList<>();

    @Nullable
    private Consumer<Block> pickListener;

    public GPStructureCandidateColumn(int x, int y, int height) {
        this.x = x;
        this.y = y;
        this.height = height;
    }

    /** 外部结构没有端口家族，候选栏平铺显示全部可选方块。 */
    public void setFlat(boolean flat) {
        this.flat = flat;
    }

    /** 必须在场景之后调用：第二级要盖在场景上面。 */
    public void attach(WidgetHolder holder) {
        // 页面会被复用，attach 会再次调用；旧页面的槽位必须丢掉，否则索引会越界错位。
        this.firstSlots.clear();
        this.secondSlots.clear();
        this.scroll = 0;
        this.secondScroll = 0;

        holder.add(this);
        holder.add(new Frame(this.x, this.y, WIDTH, this.height, () -> true));
        for (int row = 0; row < firstRowCount(); row++) {
            PinnedSlot slot = holder.add(new PinnedSlot(this.x + 1,
                    this.y + row * ROW_HEIGHT + 1));
            slot.drawBack(false);
            this.firstSlots.add(slot);
        }
        // 占位块右下角的 “+”：在槽位自己的 render 里画，保证一定盖在物品栈上。
        holder.add(new Scrollbar(this.x + WIDTH - 1, this.y, this.height,
                () -> active() ? (this.flat ? this.flatEntries.size() : this.families.size()) : 0,
                this::firstPageRows, () -> this.scroll));

        holder.add(new Frame(secondLeft(), this.y, SECOND_WIDTH, this.height,
                () -> this.openFamily != null));
        for (int index = 0; index < secondPageSize(); index++) {
            int column = index % SECOND_COLUMNS;
            int row = index / SECOND_COLUMNS;
            PinnedSlot slot = holder.add(new PinnedSlot(
                    secondLeft() + 1 + column * SECOND_SLOT,
                    this.y + row * SECOND_ROW_HEIGHT + 1));
            slot.drawBack(false);
            this.secondSlots.add(slot);
        }
        holder.add(new Scrollbar(secondLeft() + SECOND_WIDTH - 1, this.y, this.height,
                () -> this.openFamily != null ? this.members.size() : 0,
                this::secondPageRows, () -> this.secondScroll));
        applyFirst();
        applySecond();
    }

    /** 是否已经选中了某一格（此时才出现第一级的槽位与内容）。 */
    private boolean active() {
        return !this.accepted.isEmpty();
    }

    public void setCandidates(List<ItemStack> stacks) {
        this.accepted = List.copyOf(stacks);
        if (this.flat) {
            this.casings = List.of();
            this.families = List.of();
            this.flatEntries = List.copyOf(stacks);
            this.scroll = 0;
            this.openFamily = null;
            this.members = List.of();
            this.secondScroll = 0;
            applyFirst();
            applySecond();
            return;
        }
        this.flatEntries = List.of();
        List<ItemStack> shellEntries = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (isFixed(stack)) {
                shellEntries.add(stack);
            }
        }
        this.casings = List.copyOf(shellEntries);

        List<ItemStack> familyEntries = new ArrayList<>();
        // 固定候选里的第一条占着最上面那一行（不滚动），其余候选（例如铜楼梯/台阶的变种）
        // 并入一级滚动列表，玩家才能从中挑选别的变种。
        if (shellEntries.size() > 1) {
            familyEntries.addAll(shellEntries.subList(1, shellEntries.size()));
        }
        for (GPPortKind kind : FAMILY_KINDS) {
            for (GPPortMode mode : GPPortMode.values()) {
                if (!acceptsFamily(kind, mode)) {
                    continue;
                }
                ItemStack placeholder = placeholderFor(kind, mode);
                if (!placeholder.isEmpty()) {
                    familyEntries.add(placeholder);
                }
            }
        }
        this.families = List.copyOf(familyEntries);
        this.scroll = 0;
        this.openFamily = null;
        this.members = List.of();
        this.secondScroll = 0;
        applyFirst();
        applySecond();
    }

    public void clear() {
        setCandidates(List.of());
    }

    public void onPick(Consumer<Block> listener) {
        this.pickListener = listener;
    }

    private int firstRowCount() {
        return Math.max(1, this.height / ROW_HEIGHT);
    }

    private int secondVisibleRows() {
        return Math.max(1, (this.height - 1) / SECOND_ROW_HEIGHT);
    }

    private int secondPageSize() {
        return SECOND_COLUMNS * secondVisibleRows();
    }

    private int firstPageRows() {
        return this.flat ? firstRowCount() : firstRowCount() - 1;
    }

    private int secondPageRows() {
        return secondVisibleRows() * SECOND_COLUMNS;
    }

    public int secondLeft() {
        return this.x - SECOND_WIDTH;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, WIDTH, this.height);
    }

    private Bounds secondBounds() {
        return new Bounds(secondLeft(), this.y, SECOND_WIDTH, this.height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // 框与条目都是独立 widget；这个对象只是交互入口。
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (this.openFamily != null && secondBounds().contains(mouseX, mouseY)) {
            // 整个二级面板都吃点击，哪怕点在空格子上，也不能穿透成场景拾取。
            clickSecond(mouseX, mouseY);
            return true;
        }
        if (!getBounds().contains(mouseX, mouseY)) {
            this.openFamily = null;
            applySecond();
            return false;
        }
        int row = (mouseY - (this.y + 1)) / ROW_HEIGHT;
        return clickFirst(row);
    }

    private boolean clickFirst(int row) {
        if (row < 0 || row >= firstRowCount()) {
            return false;
        }
        if (this.flat) {
            int index = this.scroll + row;
            if (index < 0 || index >= this.flatEntries.size()) {
                return false;
            }
            pick(this.flatEntries.get(index));
            return true;
        }
        ItemStack stack;
        if (row == 0) {
            stack = this.casings.isEmpty() ? ItemStack.EMPTY : this.casings.getFirst();
        } else {
            int index = this.scroll + row - 1;
            stack = index >= 0 && index < this.families.size()
                    ? this.families.get(index) : ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            return false;
        }
        if (isPlaceholder(stack)) {
            openFamily(stack);
            return true;
        }
        pick(stack);
        return true;
    }

    private void openFamily(ItemStack placeholder) {
        String key = familyKey(placeholder);
        if (key.equals(this.openFamily)) {
            this.openFamily = null;
            this.members = List.of();
        } else {
            this.openFamily = key;
            this.members = portsOf(placeholder);
            this.secondScroll = 0;
        }
        applySecond();
    }

    private void clickSecond(int mouseX, int mouseY) {
        int column = (mouseX - (secondLeft() + 1)) / SECOND_SLOT;
        int row = (mouseY - (this.y + 1)) / SECOND_ROW_HEIGHT;
        if (column < 0 || column >= SECOND_COLUMNS || row < 0 || row >= secondVisibleRows()) {
            return;
        }
        int index = this.secondScroll * SECOND_COLUMNS + row * SECOND_COLUMNS + column;
        if (index < 0 || index >= this.members.size()) {
            return;
        }
        pick(this.members.get(index));
    }

    public boolean mouseScrolled(int mouseX, int mouseY, double vertical) {
        if (vertical == 0.0) {
            return false;
        }
        if (this.openFamily != null && secondBounds().contains(mouseX, mouseY)) {
            int max = Math.max(0, secondVisibleRows() - 1
                    + (this.members.size() - 1) / SECOND_COLUMNS - secondVisibleRows() + 1);
            max = Math.max(0, (this.members.size() + SECOND_COLUMNS - 1) / SECOND_COLUMNS
                    - secondVisibleRows());
            this.secondScroll = Mth.clamp(this.secondScroll
                    - (int) Math.signum(vertical), 0, max);
            applySecond();
            return true;
        }
        if (!getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        int max = Math.max(0, (this.flat ? this.flatEntries.size() : this.families.size())
                - firstPageRows());
        this.scroll = Mth.clamp(this.scroll - (int) Math.signum(vertical), 0, max);
        applyFirst();
        return true;
    }

    private void applyFirst() {
        boolean show = active();
        for (int row = 0; row < this.firstSlots.size(); row++) {
            PinnedSlot slot = this.firstSlots.get(row);
            slot.setVisible(show);
            if (!show) {
                continue;
            }
            ItemStack content;
            if (this.flat) {
                int index = this.scroll + row;
                content = index >= 0 && index < this.flatEntries.size()
                        ? this.flatEntries.get(index) : ItemStack.EMPTY;
            } else if (row == 0) {
                content = this.casings.isEmpty() ? ItemStack.EMPTY : this.casings.getFirst();
            } else {
                int index = this.scroll + row - 1;
                content = index < this.families.size()
                        ? this.families.get(index) : ItemStack.EMPTY;
            }
            slot.setMarker(!this.flat && row > 0 && !content.isEmpty()
                    && isPlaceholder(content));
            slot.setVisible(!content.isEmpty());
            slot.setContent(content.isEmpty() ? EmiStack.EMPTY : EmiStack.of(content));
        }
    }

    private void applySecond() {
        boolean show = this.openFamily != null;
        int start = this.secondScroll * SECOND_COLUMNS;
        for (int index = 0; index < this.secondSlots.size(); index++) {
            PinnedSlot slot = this.secondSlots.get(index);
            int portIndex = start + index;
            boolean present = show && portIndex < this.members.size();
            slot.setVisible(present);
            if (!present) {
                continue;
            }
            slot.setContent(EmiStack.of(this.members.get(portIndex)));
        }
    }

    private void pick(ItemStack stack) {
        if (this.pickListener != null && stack.getItem() instanceof BlockItem item) {
            this.pickListener.accept(item.getBlock());
        }
    }

    private List<ItemStack> portsOf(ItemStack placeholder) {
        String key = familyKey(placeholder);
        List<ItemStack> ports = new ArrayList<>();
        for (ItemStack stack : this.accepted) {
            if (stack.getItem() instanceof BlockItem item
                    && item.getBlock() instanceof AbstractGPPortBlock port) {
                String id = familyId(port.kind(), port.mode());
                if (id.equals(key)) {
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

    /** 非端口、非占位块（机壳、主机、线圈）直接作为一级条目，不再按家族分组。 */
    private static boolean isFixed(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return false;
        }
        return !(item.getBlock() instanceof AbstractGPPortBlock) && !isPlaceholder(stack);
    }

    private static boolean isPlaceholder(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) {
            return false;
        }
        return BuiltInRegistries.BLOCK.getKey(item.getBlock()).getPath()
                .startsWith("port_placeholder_");
    }

    private static ItemStack placeholderFor(GPPortKind kind, GPPortMode mode) {
        var item = GPItems.CASING_ITEMS.get("port_placeholder_" + familyId(kind, mode));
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

    private static final class PinnedSlot extends SlotWidget {

        private EmiStack content = EmiStack.EMPTY;
        private boolean visible = true;
        private boolean marker;

        private PinnedSlot(int x, int y) {
            super(EmiStack.EMPTY, x, y);
        }

        private void setContent(EmiStack stack) {
            this.content = stack;
        }

        private void setVisible(boolean visible) {
            this.visible = visible;
        }

        private void setMarker(boolean marker) {
            this.marker = marker;
        }

        @Override
        public Bounds getBounds() {
            return this.visible ? super.getBounds() : Bounds.EMPTY;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (!this.visible) {
                return;
            }
            // EMI 原生槽位默认在剔除开启的 GUI 状态下绘制；场景渲染会临时关掉剔除，
            // 这里显式恢复，资源包给方块加的反向第二层才不会翻到正面盖住底层。
            RenderSystem.enableCull();
            super.render(graphics, mouseX, mouseY, delta);
            if (this.marker) {
                // 画在槽位内部、物品栈之后，并把 Z 提到物品的 GUI 深度之上。
                graphics.pose().pushPose();
                graphics.pose().translate(0.0F, 0.0F, 250.0F);
                graphics.drawString(Minecraft.getInstance().font,
                        "+", getBounds().x() + 12, getBounds().y() + 9, 0xFFFFFFFF, true);
                graphics.pose().popPose();
            }
        }

        @Override
        public EmiIngredient getStack() {
            return this.content;
        }
    }

    private static final class Frame extends Widget {

        private final int x;
        private final int y;
        private final int width;
        private final int height;
        private final BooleanSupplier visible;

        private Frame(int x, int y, int width, int height,
                      BooleanSupplier visible) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.visible = visible;
        }

        @Override
        public Bounds getBounds() {
            return new Bounds(this.x, this.y, this.width, this.height);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (!this.visible.getAsBoolean()) {
                return;
            }
            graphics.fill(this.x, this.y, this.x + this.width, this.y + this.height, 0xFF8B8B8B);
            graphics.fill(this.x, this.y, this.x + this.width, this.y + 1, 0xFF373737);
            graphics.fill(this.x, this.y + this.height - 1, this.x + this.width,
                    this.y + this.height, 0xFF373737);
            graphics.fill(this.x, this.y, this.x + 1, this.y + this.height, 0xFF373737);
            graphics.fill(this.x + this.width - 1, this.y, this.x + this.width,
                    this.y + this.height, 0xFF373737);
        }
    }

    /** 一条 1px 滚动条，位置随 scroll 移动，和主项目一致。 */
    private static final class Scrollbar extends Widget {

        private static final int MIN_THUMB = 10;

        private final int x;
        private final int y;
        private final int height;
        private final IntSupplier total;
        private final IntSupplier page;
        private final IntSupplier offset;

        private Scrollbar(int x, int y, int height,
                           IntSupplier total,
                           IntSupplier page,
                           IntSupplier offset) {
            this.x = x;
            this.y = y;
            this.height = height;
            this.total = total;
            this.page = page;
            this.offset = offset;
        }

        @Override
        public Bounds getBounds() {
            return new Bounds(this.x, this.y, 1, this.height);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int totalRows = this.total.getAsInt();
            int pageRows = this.page.getAsInt();
            if (totalRows <= pageRows || pageRows <= 0) {
                return;
            }
            graphics.fill(this.x, this.y, this.x + 1, this.y + this.height, 0xFF373737);
            int thumb = Math.max(MIN_THUMB, this.height * pageRows / totalRows);
            int travel = this.height - thumb;
            int maxScroll = totalRows - pageRows;
            int thumbY = this.y + travel * this.offset.getAsInt() / maxScroll;
            graphics.fill(this.x, thumbY, this.x + 1, thumbY + thumb, 0xFFC6C6C6);
        }
    }
}
