package net.fodoth.skina.goldenparadigm.impl.client.gui.tool;

import com.mojang.blaze3d.platform.InputConstants;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButton;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButtonSprite;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetToolMarkPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetToolModePacket;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** 金集志的建筑手杖界面：标记格、横向选择栏与玩家物品栏。 */
public class GPJizhiStaffScreen extends Screen {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            GoldenParadigm.MODID, "textures/gui/jizhi_staff_screen.png");

    private static final TagKey<Item> STEPSTONE_TAG =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "stepstone"));

    private static final int PANEL_WIDTH = 178;
    private static final int PANEL_HEIGHT = 178;
    private static final int SLOT = 18;
    private static final int VISIBLE = 9;
    private static final int GRID_WIDTH = VISIBLE * SLOT;

    private static final int MARK_X = 80;
    private static final int MARK_Y = 31;
    private static final int BAR_X = 8;
    private static final int BAR_Y = 71;
    private static final int BAR_WIDTH = GRID_WIDTH;
    private static final int BAR_HEIGHT = SLOT;
    private static final int SCROLLBAR_X = BAR_X;
    private static final int SCROLLBAR_Y = 90;
    private static final int SCROLLBAR_WIDTH = GRID_WIDTH;
    private static final int SCROLLBAR_HEIGHT = 4;

    private static final int INVENTORY_X = 8;
    private static final int INVENTORY_Y = 94;
    private static final int HOTBAR_Y = 152;

    private static final int ICON_X = 8;
    private static final int ICON_Y = 8;
    private static final int TITLE_X = 28;
    private static final int TITLE_Y = 12;

    private static final int SCROLLBAR_TRACK = 0xFF373737;
    private static final int SCROLLBAR_BORDER = 0xFF8B8B8B;
    private static final int SCROLLBAR_MARKER = 0xFFC6C6C6;

    private static final int BUTTON_X = 138;
    private static final int BUTTON_Y = 13;
    private static final int BUTTON_STEP = 14;
    private static final int BUTTON_WIDTH = 22;
    private static final int BUTTON_HEIGHT = 11;
    private static final int BUTTON_STATE_STEP = 22;
    private static final int BUTTON_PLATE_V = 178;
    private static final int AIR_ICON_V = 189;
    private static final int MULTI_ICON_V = 200;
    private static final int DESTROY_ICON_V = 211;
    private static final int SNEAK_ICON_V = 222;
    private static final GPButtonSprite BUTTON_SPRITE =
            new GPButtonSprite(0, BUTTON_PLATE_V, BUTTON_WIDTH, BUTTON_HEIGHT, BUTTON_STATE_STEP);

    private final GPButton airButton = new GPButton(BUTTON_SPRITE, BUTTON_SPRITE,
            BUTTON_X, BUTTON_Y, () -> List.of(Component.translatable(
            isToggle(GPJizhiStaffItem.Toggle.AIR)
                    ? "gui.goldenparadigm.jizhi_staff.mode.air"
                    : "gui.goldenparadigm.jizhi_staff.mode.ground")));
    private final GPButton multiButton = new GPButton(BUTTON_SPRITE, BUTTON_SPRITE,
            BUTTON_X, BUTTON_Y + BUTTON_STEP, () -> List.of(Component.translatable(
            isToggle(GPJizhiStaffItem.Toggle.MULTI)
                    ? "gui.goldenparadigm.jizhi_staff.mode.multi"
                    : "gui.goldenparadigm.jizhi_staff.mode.single")));
    private final GPButton destroyButton = new GPButton(BUTTON_SPRITE, BUTTON_SPRITE,
            BUTTON_X, BUTTON_Y + BUTTON_STEP * 2, () -> List.of(Component.translatable(
            isToggle(GPJizhiStaffItem.Toggle.DESTROY)
                    ? "gui.goldenparadigm.jizhi_staff.mode.destroy"
                    : "gui.goldenparadigm.jizhi_staff.mode.build")));
    private final GPButton sneakButton = new GPButton(BUTTON_SPRITE, BUTTON_SPRITE,
            BUTTON_X, BUTTON_Y + BUTTON_STEP * 3, () -> List.of(Component.translatable(
            isToggle(GPJizhiStaffItem.Toggle.SNEAK_INVERT)
                    ? "gui.goldenparadigm.jizhi_staff.mode.sneak_invert"
                    : "gui.goldenparadigm.jizhi_staff.mode.sneak_normal")));
    private final List<GPButton> modeButtons = List.of(
            this.airButton, this.multiButton, this.destroyButton, this.sneakButton);

    private final InteractionHand hand;
    private List<ItemStack> options = List.of();
    private int scrollOffset;
    private boolean draggingScrollbar;
    private int heldButton = -1;

    public GPJizhiStaffScreen(InteractionHand hand) {
        super(Component.translatable("gui.goldenparadigm.jizhi_staff.select_placement"));
        this.hand = hand;
    }

    @Override
    protected void init() {
        this.options = collectOptions();
        this.scrollOffset = Mth.clamp(this.scrollOffset, 0, maxScroll());
    }

    private static List<ItemStack> collectOptions() {
        List<ItemStack> stacks = new ArrayList<>();
        BuiltInRegistries.ITEM.getTag(STEPSTONE_TAG).ifPresent(named ->
                named.forEach(holder -> {
                    Item item = holder.value();
                    if (item instanceof BlockItem) {
                        stacks.add(new ItemStack(item));
                    }
                }));
        return List.copyOf(stacks);
    }

    private int maxScroll() {
        return Math.max(0, this.options.size() - VISIBLE);
    }

    public int panelLeft() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    public int panelTop() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    public int panelWidth() {
        return PANEL_WIDTH;
    }

    public int panelHeight() {
        return PANEL_HEIGHT;
    }

    private static boolean inside(int x, int y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }

    @Nullable
    private LocalPlayer localPlayer() {
        return Minecraft.getInstance().player;
    }

    private ItemStack currentStaff() {
        LocalPlayer player = localPlayer();
        if (player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = player.getItemInHand(this.hand);
        return stack.is(GPItems.JIZHI_STAFF.get()) ? stack : ItemStack.EMPTY;
    }

    private ItemStack markedStack() {
        ItemStack staff = currentStaff();
        return staff.isEmpty() ? ItemStack.EMPTY : GPJizhiStaffItem.markedStack(staff);
    }

    private boolean isToggle(@NotNull GPJizhiStaffItem.Toggle toggle) {
        ItemStack staff = currentStaff();
        return !staff.isEmpty() && GPJizhiStaffItem.isEnabled(staff, toggle);
    }

    private void toggleMode(@NotNull GPJizhiStaffItem.Toggle toggle) {
        ItemStack staff = currentStaff();
        if (staff.isEmpty()) {
            return;
        }
        boolean value = !GPJizhiStaffItem.isEnabled(staff, toggle);
        GPJizhiStaffItem.setEnabled(staff, toggle, value);
        PacketDistributor.sendToServer(new C2SSetToolModePacket(
                toggle, value, this.hand == InteractionHand.OFF_HAND));
    }

    private int modeButtonAt(double mouseX, double mouseY) {
        for (int index = 0; index < this.modeButtons.size(); index++) {
            if (this.modeButtons.get(index).hits(mouseX, mouseY, panelLeft(), panelTop())) {
                return index;
            }
        }
        return -1;
    }

    private void toggleModeButton(int index) {
        switch (index) {
            case 0 -> toggleMode(GPJizhiStaffItem.Toggle.AIR);
            case 1 -> toggleMode(GPJizhiStaffItem.Toggle.MULTI);
            case 2 -> toggleMode(GPJizhiStaffItem.Toggle.DESTROY);
            case 3 -> toggleMode(GPJizhiStaffItem.Toggle.SNEAK_INVERT);
            default -> {
            }
        }
    }

    private int iconUFor(@NotNull GPJizhiStaffItem.Toggle toggle) {
        boolean enabled = isToggle(toggle);
        if (toggle == GPJizhiStaffItem.Toggle.SNEAK_INVERT) {
            return enabled ? 0 : BUTTON_STATE_STEP;
        }
        return enabled ? BUTTON_STATE_STEP : 0;
    }

    /** 由界面与 JEI/EMI 拖拽共用：把标记设置为给定物品并同步到服务端。 */
    public void setMarkedItem(@NotNull ItemStack marked) {
        if (marked.isEmpty()) {
            return;
        }
        ItemStack staff = currentStaff();
        if (staff.isEmpty()) {
            return;
        }
        GPJizhiStaffItem.setMarkedItem(staff, marked.getItem());
        PacketDistributor.sendToServer(new C2SSetToolMarkPacket(
                BuiltInRegistries.ITEM.getKey(marked.getItem()),
                this.hand == InteractionHand.OFF_HAND));
    }

    public Rect2i markSlotArea() {
        return new Rect2i(panelLeft() + MARK_X, panelTop() + MARK_Y, SLOT, SLOT);
    }

    public boolean isMarkSlotAt(int mouseX, int mouseY) {
        return inside(mouseX - panelLeft(), mouseY - panelTop(), MARK_X, MARK_Y, SLOT, SLOT);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x80101010);

        int left = panelLeft();
        int top = panelTop();
        graphics.blit(TEXTURE, left, top, PANEL_WIDTH, PANEL_HEIGHT,
                0, 0, PANEL_WIDTH, PANEL_HEIGHT, 256, 256);

        graphics.renderItem(new ItemStack(GPItems.JIZHI_STAFF.get()),
                left + ICON_X, top + ICON_Y);
        graphics.drawString(this.font,
                Component.translatable("gui.goldenparadigm.jizhi_staff.select_placement"),
                left + TITLE_X, top + TITLE_Y, 0xFF404040, false);

        int localX = mouseX - left;
        int localY = mouseY - top;
        ItemStack marked = markedStack();

        if (inside(localX, localY, MARK_X, MARK_Y, SLOT, SLOT)) {
            graphics.fill(left + MARK_X, top + MARK_Y,
                    left + MARK_X + SLOT, top + MARK_Y + SLOT, 0x30FFFFFF);
        }
        if (!marked.isEmpty()) {
            graphics.renderItem(marked, left + MARK_X + 1, top + MARK_Y + 1);
            graphics.renderItemDecorations(this.font, marked.copyWithCount(1),
                    left + MARK_X + 1, top + MARK_Y + 1);
        }

        int hoveredColumn = inside(localX, localY, BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT)
                ? Mth.clamp((localX - BAR_X) / SLOT, 0, VISIBLE - 1)
                : -1;
        for (int column = 0; column < VISIBLE; column++) {
            int index = this.scrollOffset + column;
            if (index >= this.options.size()) {
                break;
            }
            int cellX = BAR_X + column * SLOT;
            if (column == hoveredColumn) {
                graphics.fill(left + cellX, top + BAR_Y,
                        left + cellX + SLOT, top + BAR_Y + BAR_HEIGHT, 0x40FFFFFF);
            }
            ItemStack option = this.options.get(index);
            graphics.renderItem(option, left + cellX + 1, top + BAR_Y + 1);
            graphics.renderItemDecorations(this.font, option,
                    left + cellX + 1, top + BAR_Y + 1);
        }

        renderScrollbar(graphics, left, top);
        renderInventory(graphics, left, top);
        renderModeButtons(graphics, left, top, mouseX, mouseY);
        InventoryHit inventoryHit = inventoryHitAt(localX, localY);
        if (inventoryHit != null) {
            AbstractContainerScreen.renderSlotHighlight(graphics,
                    left + inventoryHit.x(), top + inventoryHit.y(), 0);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderHoverTooltip(graphics, mouseX, mouseY);
        GPButton.renderTooltips(graphics, this.font, this.modeButtons,
                mouseX, mouseY, left, top);
    }

    private void renderScrollbar(GuiGraphics graphics, int left, int top) {
        int x = left + SCROLLBAR_X;
        int y = top + SCROLLBAR_Y;
        graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + SCROLLBAR_HEIGHT, SCROLLBAR_BORDER);
        graphics.fill(x + 1, y + 1, x + SCROLLBAR_WIDTH - 1, y + SCROLLBAR_HEIGHT - 1,
                SCROLLBAR_TRACK);

        int innerWidth = SCROLLBAR_WIDTH - 2;
        int total = this.options.size();
        int markerWidth = total <= 0
                ? innerWidth
                : Math.clamp(Math.round(innerWidth * (float) VISIBLE / (float) total),
                        12, innerWidth);
        int max = maxScroll();
        int travel = innerWidth - markerWidth;
        int markerX = x + 1 + (max <= 0
                ? 0
                : Math.round(travel * (float) this.scrollOffset / (float) max));
        graphics.fill(markerX, y + 1, markerX + markerWidth, y + SCROLLBAR_HEIGHT - 1,
                SCROLLBAR_MARKER);
    }

    private void renderModeButtons(GuiGraphics graphics, int left, int top,
                                   int mouseX, int mouseY) {
        int[] iconVs = {AIR_ICON_V, MULTI_ICON_V, DESTROY_ICON_V, SNEAK_ICON_V};
        GPJizhiStaffItem.Toggle[] toggles = {
                GPJizhiStaffItem.Toggle.AIR,
                GPJizhiStaffItem.Toggle.MULTI,
                GPJizhiStaffItem.Toggle.DESTROY,
                GPJizhiStaffItem.Toggle.SNEAK_INVERT};
        for (int index = 0; index < this.modeButtons.size(); index++) {
            GPButton button = this.modeButtons.get(index);
            boolean held = this.heldButton == index
                    && button.hits(mouseX, mouseY, left, top);
            button.draw(graphics, TEXTURE, held, iconUFor(toggles[index]), iconVs[index],
                    left, top);
        }
    }

    private void renderInventory(GuiGraphics graphics, int left, int top) {
        LocalPlayer player = localPlayer();
        if (player == null) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < VISIBLE; column++) {
                ItemStack stack = inventory.getItem(9 + row * 9 + column);
                renderInventoryStack(graphics, stack,
                        left + INVENTORY_X + column * SLOT + 1,
                        top + INVENTORY_Y + row * SLOT + 1);
            }
        }
        for (int column = 0; column < VISIBLE; column++) {
            ItemStack stack = inventory.getItem(column);
            renderInventoryStack(graphics, stack,
                    left + INVENTORY_X + column * SLOT + 1,
                    top + HOTBAR_Y + 1);
        }
    }

    private void renderInventoryStack(GuiGraphics graphics, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        graphics.renderItem(stack, x, y);
        graphics.renderItemDecorations(this.font, stack, x, y);
    }

    @Nullable
    private InventoryHit inventoryHitAt(int localX, int localY) {
        LocalPlayer player = localPlayer();
        if (player == null) {
            return null;
        }
        Inventory inventory = player.getInventory();
        for (int row = 0; row < 3; row++) {
            if (inside(localX, localY, INVENTORY_X, INVENTORY_Y + row * SLOT,
                    GRID_WIDTH, SLOT)) {
                int column = (localX - INVENTORY_X) / SLOT;
                return new InventoryHit(
                        INVENTORY_X + column * SLOT + 1,
                        INVENTORY_Y + row * SLOT + 1,
                        inventory.getItem(9 + row * 9 + column));
            }
        }
        if (inside(localX, localY, INVENTORY_X, HOTBAR_Y, GRID_WIDTH, SLOT)) {
            int column = (localX - INVENTORY_X) / SLOT;
            return new InventoryHit(
                    INVENTORY_X + column * SLOT + 1,
                    HOTBAR_Y + 1,
                    inventory.getItem(column));
        }
        return null;
    }

    @Nullable
    public SlotHit hoveredItemAt(double mouseX, double mouseY) {
        int localX = (int) (mouseX - panelLeft());
        int localY = (int) (mouseY - panelTop());
        if (inside(localX, localY, BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT)) {
            int column = Mth.clamp((localX - BAR_X) / SLOT, 0, VISIBLE - 1);
            int index = this.scrollOffset + column;
            if (index < this.options.size()) {
                ItemStack stack = this.options.get(index);
                if (!stack.isEmpty()) {
                    return new SlotHit(stack,
                            panelLeft() + BAR_X + column * SLOT + 1,
                            panelTop() + BAR_Y + 1);
                }
            }
        }
        if (inside(localX, localY, MARK_X, MARK_Y, SLOT, SLOT)) {
            ItemStack marked = markedStack();
            if (!marked.isEmpty()) {
                return new SlotHit(marked,
                        panelLeft() + MARK_X + 1, panelTop() + MARK_Y + 1);
            }
        }
        InventoryHit inventoryHit = inventoryHitAt(localX, localY);
        if (inventoryHit != null && !inventoryHit.stack().isEmpty()) {
            return new SlotHit(inventoryHit.stack(),
                    panelLeft() + inventoryHit.x(), panelTop() + inventoryHit.y());
        }
        return null;
    }

    private void renderHoverTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        SlotHit hit = hoveredItemAt(mouseX, mouseY);
        if (hit == null) {
            return;
        }
        ItemStack stack = hit.stack();
        if (this.minecraft != null) {
            graphics.renderTooltip(this.font, getTooltipFromItem(this.minecraft, stack),
                    stack.getTooltipImage(), stack, mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY,
                                 float partialTick) {
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int localX = (int) (mouseX - panelLeft());
        int localY = (int) (mouseY - panelTop());
        boolean overBar = inside(localX, localY, BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT)
                || inside(localX, localY, SCROLLBAR_X, SCROLLBAR_Y,
                SCROLLBAR_WIDTH, SCROLLBAR_HEIGHT);
        if (overBar && scrollY != 0) {
            int delta = scrollY < 0 ? 1 : -1;
            this.scrollOffset = Mth.clamp(this.scrollOffset + delta, 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int buttonIndex = modeButtonAt(mouseX, mouseY);
            if (buttonIndex >= 0) {
                this.heldButton = buttonIndex;
                return true;
            }
            int localX = (int) (mouseX - panelLeft());
            int localY = (int) (mouseY - panelTop());
            if (inside(localX, localY, SCROLLBAR_X, SCROLLBAR_Y,
                    SCROLLBAR_WIDTH, SCROLLBAR_HEIGHT)) {
                this.draggingScrollbar = true;
                scrollToMouseX(mouseX);
                return true;
            }
            if (inside(localX, localY, BAR_X, BAR_Y, BAR_WIDTH, BAR_HEIGHT)) {
                int column = (localX - BAR_X) / SLOT;
                int index = this.scrollOffset + column;
                if (index >= 0 && index < this.options.size()) {
                    setMarkedItem(this.options.get(index));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (this.draggingScrollbar && button == 0) {
            scrollToMouseX(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.heldButton >= 0) {
            int pressed = this.heldButton;
            this.heldButton = -1;
            if (modeButtonAt(mouseX, mouseY) == pressed) {
                toggleModeButton(pressed);
            }
            return true;
        }
        if (this.draggingScrollbar && button == 0) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void scrollToMouseX(double mouseX) {
        double innerLeft = panelLeft() + SCROLLBAR_X + 1;
        double innerWidth = SCROLLBAR_WIDTH - 2;
        double progress = Mth.clamp((mouseX - innerLeft) / innerWidth, 0.0, 1.0);
        this.scrollOffset = (int) Math.round(progress * maxScroll());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.minecraft != null && this.minecraft.options.keyInventory
                .isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private record InventoryHit(int x, int y, ItemStack stack) {
    }

    public record SlotHit(ItemStack stack, int x, int y) {
    }
}
