package net.fodoth.skina.goldenparadigm.multiblock.machine.item.tooltip;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 悬停中的 tooltip 当前描述的是哪一等级。
 *
 * <p>{@code appendHoverText} 拿不到输入状态也拿不到时钟，所以轮播只能自己记时。
 * 时钟由 {@link #tier} 自身推进：tooltip 每帧调用一次，它既是轮播的驱动者也是读取者，
 * 两边不会对“正在描述哪个物品”产生分歧。</p>
 */
public final class GPTooltipTierPreview {

    /** 每个等级停留多久。 */
    private static final long CYCLE_MS = 2_000L;

    @Nullable
    private static ItemStack owner;

    private static int tier = 1;

    private static long shownAt;

    private GPTooltipTierPreview() {
    }

    /**
     * 这个物品当前该描述的等级；停留时间到了就推进一格。
     *
     * <p>换物品立即从第一级重新开始，而不是接着上一台机器的进度。</p>
     */
    public static int tier(ItemStack stack, int tierCount) {
        if (tierCount <= 1) {
            return 1;
        }

        long now = System.currentTimeMillis();
        if (!sameItem(owner, stack)) {
            owner = stack.copyWithCount(1);
            tier = 1;
            shownAt = now;
            return 1;
        }

        long elapsed = now - shownAt;
        if (elapsed >= CYCLE_MS) {
            // 用整除一次补齐，卡帧或暂停后轮播不会永久落后于时钟。
            long steps = elapsed / CYCLE_MS;
            shownAt += steps * CYCLE_MS;
            tier = (int) ((tier - 1 + steps) % tierCount) + 1;
        }
        return Math.clamp(tierCount, 1, tier);
    }

    private static boolean sameItem(@Nullable ItemStack left, ItemStack right) {
        return left != null && !left.isEmpty() && ItemStack.isSameItem(left, right);
    }
}
