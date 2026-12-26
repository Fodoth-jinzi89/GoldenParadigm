package net.fodoth.skina.goldenparadigm.impl.common.tool;

import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 建筑手杖界面的容器菜单：只包含玩家背包与快捷栏。
 *
 * <p>打开界面的那把手杖所在格被锁定，不能拿起、放入或交换；其余背包格保持正常操作。</p>
 */
public class GPJizhiStaffMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 9;
    public static final int ROWS = 3;
    public static final int SLOT = 18;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 94;
    public static final int HOTBAR_Y = 152;

    private final InteractionHand hand;

    public GPJizhiStaffMenu(int containerId, Inventory inventory, InteractionHand hand) {
        super(GPMenus.JIZHI_STAFF.get(), containerId);
        this.hand = hand;
        int locked = hand == InteractionHand.MAIN_HAND
                ? inventory.selected : Inventory.SLOT_OFFHAND;
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int index = 9 + row * COLUMNS + column;
                this.addSlot(new LockedSlot(inventory, index,
                        INVENTORY_X + column * SLOT + 1, INVENTORY_Y + row * SLOT + 1,
                        index == locked));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            this.addSlot(new LockedSlot(inventory, column,
                    INVENTORY_X + column * SLOT + 1, HOTBAR_Y + 1,
                    column == locked));
        }
    }

    public InteractionHand hand() {
        return this.hand;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return player.getItemInHand(this.hand).is(GPItems.JIZHI_STAFF.get());
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem() || slot instanceof LockedSlot locked && locked.locked) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 27) {
            if (!this.moveItemStackTo(stack, 27, 36, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, 27, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    private static final class LockedSlot extends Slot {

        private final boolean locked;

        private LockedSlot(Inventory inventory, int index, int x, int y, boolean locked) {
            super(inventory, index, x, y);
            this.locked = locked;
        }

        @Override
        public boolean mayPickup(@NotNull Player player) {
            return !this.locked;
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return !this.locked;
        }

        @Override
        public boolean allowModification(@NotNull Player player) {
            return !this.locked;
        }
    }
}
