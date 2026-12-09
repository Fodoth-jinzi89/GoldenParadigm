package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import net.neoforged.neoforge.items.IItemHandler;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import net.minecraft.world.level.Level;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 把反应的输入与端口实际持有的内容做匹配。
 *
 * <p>自己写而不用原实现的 {@code GPRecipeMatcher}，理由只有一个：那个匹配器用
 * {@code ItemStack.isSameItemSameComponents} 比较，于是原料要么点名一个组件完全一致的栈，
 * 要么什么都匹配不上。冷却剂单元会因多出储热组件而失去匹配，“任意磨损”正是精确比较表达不了的
 * 情形。</p>
 *
 * <p>原版的形状/无序匹配器有同样限制，所以这里沿用它们的形状：每个条目声明一个数量与一条规则，
 * 规则被满足时从池中扣减。相对原版多出来的，是物品条目可以携带的两条规则——精确组件（默认）
 * 与仅按 id（{@code any_components}）。</p>
 *
 * <p>刻意不依赖原实现的类型，这样既能独立推敲，也能让机器用同一份代码做匹配、做可行性检查与做
 * 扣除，无需三条不同的路径：通过 {@link #plan} 的合成，正好就是机器能接下的合成。</p>
 */
public final class GPRecipeMatcher {

    private GPRecipeMatcher() {
    }

    /**
     * 一次成功匹配会从池中各条目扣除多少，无法满足时返回 {@code null}。
     *
     * <p>先满足精确条目，再处理宽松条目。顺序很关键：宽松条目接受该物品的任意栈，若让它先跑，
     * 可能拿走精确条目点名的那一份，使该条目不够——明明原料齐备，配方却被拒绝。最严格的规则
     * 优先，两者才不会互相抢。</p>
     *
     * <p>返回结果而不直接扣除，调用方就能在不改动任何东西的前提下检查：可行性检查对端口的副本
     * 运行它，扣除对真实的 handler 运行它。</p>
     */
    public static int[] plan(List<GPRecipeStack> inputs, long multiplier, List<ItemStack> pool) {
        int[] used = new int[pool.size()];

        for (GPRecipeStack entry : inputs) {
            if (entry.kind() != GPRecipeStack.Kind.ITEM || entry.anyComponents()) {
                continue;
            }
            if (!take(entry, multiplier, pool, used)) {
                return null;
            }
        }
        for (GPRecipeStack entry : inputs) {
            if (entry.kind() != GPRecipeStack.Kind.ITEM || !entry.anyComponents()) {
                continue;
            }
            if (!take(entry, multiplier, pool, used)) {
                return null;
            }
        }
        return used;
    }

    /**
     * 单看输入，端口最多还能支持几份。
     *
     * <p>用除法算而不是逐个倍率试：每个条目的需求随份数线性增长，其存量直接除出一个上限，
     * 最紧的那个条目说了算。这是上界而不是答案——条目之间可能抢同一个栈，产物空间也没考虑——
     * 而这正是一个搜索区间需要的。</p>
     *
     * <p>{@code baseCopies} 是配方已经乘过的份数（并行数），所以结果与调用方要找的批次倍率
     * 同单位。没有可除之物的配方——即没有匹配条目——返回 {@link Long#MAX_VALUE}。</p>
     */
    public static long capacity(List<GPRecipeStack> inputs, long baseCopies,
                                List<ItemStack> itemPool, List<FluidStack> fluidPool) {
        long copies = Math.max(1L, baseCopies);
        long ceiling = Long.MAX_VALUE;
        for (GPRecipeStack entry : inputs) {
            long perCopy = entry.amount() * copies;
            if (perCopy <= 0) {
                continue;
            }
            long stock = switch (entry.kind()) {
                case ITEM -> itemStock(entry, itemPool);
                case FLUID -> fluidStock(entry, fluidPool);
                default -> -1L;
            };
            if (stock < 0) {
                continue;
            }
            ceiling = Math.min(ceiling, stock / perCopy);
        }
        return ceiling;
    }

    /** 该条目接受的栈的总数；物品未知时返回 {@code -1}。 */
    private static long itemStock(GPRecipeStack entry, List<ItemStack> pool) {
        Item item = entry.item();
        if (item == null) {
            return -1L;
        }
        long stock = 0;
        for (ItemStack available : pool) {
            if (!available.is(item)) {
                continue;
            }
            if (!entry.anyComponents() && !matchesExactly(entry, available)) {
                continue;
            }
            stock += available.getCount();
        }
        return stock;
    }

    /** 该条目流体的总量；流体未知时返回 {@code -1}。 */
    private static long fluidStock(GPRecipeStack entry, List<FluidStack> pool) {
        Fluid fluid = entry.fluid();
        if (fluid == null) {
            return -1L;
        }
        long stock = 0;
        for (FluidStack available : pool) {
            if (available.getFluid().equals(fluid)) {
                stock += available.getAmount();
            }
        }
        return stock;
    }

    /** 从池中扣除一个物品条目所需的数量。 */
    private static boolean take(GPRecipeStack entry, long multiplier,
                                List<ItemStack> pool, int[] used) {
        Item item = entry.item();
        if (item == null) {
            return false;
        }
        long needed = entry.amount() * multiplier;
        if (needed <= 0) {
            return true;
        }

        for (int index = 0; index < pool.size() && needed > 0; index++) {
            ItemStack available = pool.get(index);
            if (!available.is(item)) {
                continue;
            }
            // plan() 已经把两条规则分开了，所以这一条目只需套用自己的规则。
            if (!entry.anyComponents() && !matchesExactly(entry, available)) {
                continue;
            }
            long free = available.getCount() - used[index];
            if (free <= 0) {
                continue;
            }
            long taken = Math.min(needed, free);
            used[index] += (int) taken;
            needed -= taken;
        }

        return needed <= 0;
    }

    /**
     * 池中的栈是否正是该条目点名的那个。
     *
     * <p>没有组件规则的条目点名的是一份普通栈，所以用过的冷却剂单元满足不了它——这正是宽松规则
     * 存在的全部理由。</p>
     */
    private static boolean matchesExactly(GPRecipeStack entry, ItemStack candidate) {
        ItemStack template = entry.toItemStack();
        return !template.isEmpty()
                && ItemStack.isSameItemSameComponents(template, candidate);
    }

    /**
     * 池中是否备齐了反应所需的每种流体。
     *
     * <p>流体没有组件规则，所以这里只是按流体 id 做数量检查。</p>
     */
    public static boolean matchesFluids(List<GPRecipeStack> inputs, long multiplier,
                                        List<FluidStack> pool) {
        for (GPRecipeStack entry : inputs) {
            if (entry.kind() != GPRecipeStack.Kind.FLUID) {
                continue;
            }
            Fluid fluid = entry.fluid();
            if (fluid == null) {
                return false;
            }
            long needed = entry.amount() * multiplier;
            for (FluidStack available : pool) {
                if (needed <= 0) {
                    break;
                }
                if (!available.getFluid().equals(fluid)) {
                    continue;
                }
                needed -= available.getAmount();
            }
            if (needed > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 配方产出的物品输出，宽松条目的模板已解析。
     *
     * <p>输出条目可以与某个宽松输入条目同名——一次修复就是用过的单元变成新的——其模板本来就是
     * 干净的栈，所以这里不需要特殊处理。保留成方法，是为了让机器只有一处把条目变成栈。</p>
     */
    public static List<ItemStack> itemOutputs(List<GPRecipeStack> outputs) {
        List<ItemStack> stacks = new ArrayList<>();
        for (GPRecipeStack entry : outputs) {
            if (entry.kind() != GPRecipeStack.Kind.ITEM) {
                continue;
            }
            ItemStack stack = entry.toItemStack();
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        return stacks;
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
                // IFluidHandler.drain 每次只清空一个罐。通用总成会把一种流体分散在多个格里，
                // 所以一次调用会在第一格就停下、把其余留在原地——持续索取，直到 handler 不再给出。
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
    public static boolean matches(GPMatchedRecipe matched, GPRecipeInput input, Level level) {
        return matched.matches(input, level);
    }
}
