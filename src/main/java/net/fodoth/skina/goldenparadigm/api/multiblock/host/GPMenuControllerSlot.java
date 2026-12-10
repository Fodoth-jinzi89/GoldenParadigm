package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 控制器槽：GUI 里唯一一个真实容器槽，拆除时随机器一起归还。
 *
 * <p>能否放入由容器自己回答；叠放上限与 {@link AbstractGPHostBE#CONTROLLER_SLOT_LIMIT} 一致，
 * 因此该槽等同普通存储槽，可以叠满一整叠。</p>
 */
final class GPMenuControllerSlot extends Slot {

    GPMenuControllerSlot(Container container, int index, int x, int y) {
        super(container, index, x, y);
    }

    @Override
    public boolean mayPlace(@NotNull ItemStack stack) {
        return this.container.canPlaceItem(this.getSlotIndex(), stack);
    }

    @Override
    public int getMaxStackSize() {
        return AbstractGPHostBE.CONTROLLER_SLOT_LIMIT;
    }
}
