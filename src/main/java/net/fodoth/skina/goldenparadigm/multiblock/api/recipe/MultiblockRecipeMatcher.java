package net.fodoth.skina.goldenparadigm.multiblock.api.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

/** 配方匹配与消耗的共享工具。 */
public final class MultiblockRecipeMatcher {

    private MultiblockRecipeMatcher() {
    }

    public static List<ItemStack> snapshotHandlers(List<IItemHandler> handlers) {
        List<ItemStack> pool = new ArrayList<>();
        for (IItemHandler handler : handlers) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                pool.add(handler.getStackInSlot(slot));
            }
        }
        return pool;
    }

    /**
     * 从多个端口按顺序取出 {@code wanted} 里的物品。
     *
     * <p>只做精确匹配；带组件规则的匹配由配方自己的匹配器完成。</p>
     */
    public static boolean consumeItems(List<ItemStack> wanted, List<IItemHandler> handlers) {
        for (ItemStack need : wanted) {
            if (need.isEmpty()) {
                continue;
            }
            int remaining = need.getCount();
            for (IItemHandler handler : handlers) {
                for (int slot = 0; slot < handler.getSlots() && remaining > 0; slot++) {
                    ItemStack held = handler.getStackInSlot(slot);
                    if (held.isEmpty() || !ItemStack.isSameItemSameComponents(held, need)) {
                        continue;
                    }
                    int taken = Math.min(remaining, held.getCount());
                    handler.extractItem(slot, taken, false);
                    remaining -= taken;
                }
                if (remaining <= 0) {
                    break;
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    public static void consumeFluids(List<FluidStack> wanted, List<IFluidHandler> handlers) {
        for (FluidStack need : wanted) {
            if (need.isEmpty()) {
                continue;
            }
            int remaining = need.getAmount();
            for (IFluidHandler handler : handlers) {
                if (remaining <= 0) {
                    break;
                }
                // IFluidHandler.drain only empties one tank per call. A general assembly splits a
                // fluid across cells, so a single call would stop at the first cell and leave the
                // rest behind — keep asking until the handler stops giving.
                while (remaining > 0) {
                    FluidStack drained = handler.drain(need.copyWithAmount(remaining),
                            IFluidHandler.FluidAction.EXECUTE);
                    if (drained.isEmpty()) {
                        break;
                    }
                    remaining -= drained.getAmount();
                }
            }
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean canInsertItems(List<ItemStack> stacks, List<IItemHandler> handlers) {
        if (stacks.isEmpty()) {
            return true;
        }
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                remaining.add(stack.copy());
            }
        }
        for (IItemHandler handler : handlers) {
            List<ItemStack> next = new ArrayList<>();
            for (ItemStack stack : remaining) {
                ItemStack left = stack.copy();
                for (int slot = 0; slot < handler.getSlots() && !left.isEmpty(); slot++) {
                    left = handler.insertItem(slot, left, true);
                }
                if (!left.isEmpty()) {
                    next.add(left);
                }
            }
            remaining = next;
            if (remaining.isEmpty()) {
                return true;
            }
        }
        return remaining.isEmpty();
    }

    /** 兼容旧代码里的 level 参数；原生匹配不需要它。 */
    public static boolean matches(MatchedMultiblockRecipe matched, MultiblockRecipeInput input, Level level) {
        return matched.matches(input, level);
    }
}
