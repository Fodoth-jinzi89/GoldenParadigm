package net.fodoth.skina.goldenparadigm.multiblock.port.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/**
 * 流体端口背后的储罐，并在入口处强制执行堆叠模式。
 *
 * <p>两种模式回答同一个问题：单一流体能否占满整个舱室？</p>
 *
 * <p>单格模式回答不能。流体只能进入已经在装它的那个罐，或者第一个空罐——并且只到该罐自身的容量
 * 上限。于是以不同速率到达的两种流体都能进来：快的那种装满自己的罐就停在那里，而不会溢出到慢的
 * 那种需要的罐里。这正是由一根混合管道供料的双罐舱室还能正常工作的原因。</p>
 *
 * <p>多格模式回答可以。流体能占多少空位就占多少，一罐接一罐，于是舱室可以被一种流体完全占满，
 * 下一种就被拒之门外。这是刻意为之：玩家借此要求更大的单流体缓冲。</p>
 */
public class GPPortFluidStorage implements IFluidHandler {

    private static final String TAG_TANKS = "Tanks";
    private static final String TAG_FLUID = "Fluid";
    private static final String TAG_AMOUNT = "Amount";

    private final FluidTank[] tanks;
    /** 实时从端口读取，因此切换开关会立刻作用于下一次插入。 */
    private final BooleanSupplier singleCell;
    /**
     * 可用的储罐数量，与模式一样实时读取。
     *
     * <p>总成端口按整个布局的大小构建这个存储，再由玩家的开关决定其中多少属于本种类。拒绝配额
     * 之外的罐，可以让存储对象本身——以及所有对它的引用——在切换时保持完好，而重建做不到这一点。</p>
     */
    private IntSupplier quota = () -> Integer.MAX_VALUE;
    /**
     * 一次请求实际最多能被取走多少，单位 mB。
     *
     * <p>在入口处询问，且在配额已经选出储罐之后。总成让四个种类共用一份字节预算，因此一个允许
     * 占用全部罐的种类，也仍不能取走部件已剩余份额之外的部分——正因如此，一个种类借用其他种类的
     * 份额时，谁都不会超过总量。</p>
     */
    private IntUnaryOperator room = wanted -> wanted;
    private Runnable changedHook = () -> {
    };

    public GPPortFluidStorage(int tankCount, int tankCapacity, BooleanSupplier singleCell) {
        this.tanks = new FluidTank[Math.max(1, tankCount)];
        for (int index = 0; index < this.tanks.length; index++) {
            this.tanks[index] = new FluidTank(tankCapacity) {
                @Override
                protected void onContentsChanged() {
                    GPPortFluidStorage.this.changedHook.run();
                }
            };
        }
        this.singleCell = singleCell;
    }

    /**
     * 限制本存储可以使用的储罐数量。
     *
     * <p>每次写入时询问，而不是在构造时确定，这样玩家的开关会在下一次插入时生效，无需替换存储对象。</p>
     */
    public void setQuota(IntSupplier quota) {
        this.quota = quota;
    }

    /** 限制本存储一次请求最多能取走多少，供共享预算的端口使用。 */
    public void setRoom(IntUnaryOperator room) {
        this.room = room;
    }

    /** 某个储罐下标是否在配额之内。 */
    private boolean inQuota(int tank) {
        return tank < this.quota.getAsInt();
    }

    public void setChangedHook(Runnable hook) {
        this.changedHook = hook;
    }

    /** 所有储罐的 mB 总量。 */
    public int totalAmount() {
        int total = 0;
        for (FluidTank tank : this.tanks) {
            total += tank.getFluidAmount();
        }
        return total;
    }

    public int tankCount() {
        return this.tanks.length;
    }

    /** 非空的储罐，供窗口显示使用。 */
    public List<FluidStack> contents() {
        List<FluidStack> out = new ArrayList<>();
        for (FluidTank tank : this.tanks) {
            if (!tank.isEmpty()) {
                out.add(tank.getFluid());
            }
        }
        return out;
    }

    // ---- 模式决定流体可以去哪里 ----

    /**
     * 该流体被允许进入的储罐，必须拒绝时为 {@code null}。
     *
     * <p>多格模式下就是第一个有空位的罐。单格模式下则是已经在装该流体的罐，否则是第一个空罐——
     * 绝不会是装着别的东西的罐，这正是该模式提供的全部保护。</p>
     */
    @Nullable
    private FluidTank admit(FluidStack resource) {
        // 已经在装该流体的罐总能接受更多，两种模式下都是如此。
        for (int index = 0; index < this.tanks.length; index++) {
            FluidTank tank = this.tanks[index];
            if (inQuota(index) && !tank.isEmpty() && tank.getFluid().is(resource.getFluid())) {
                return tank;
            }
        }
        if (!this.singleCell.getAsBoolean()) {
            for (int index = 0; index < this.tanks.length; index++) {
                FluidTank tank = this.tanks[index];
                if (inQuota(index) && tank.getFluidAmount() < tank.getCapacity()) {
                    return tank;
                }
            }
            return null;
        }
        // 单格模式：只有空罐才能开始装新的东西。
        for (int index = 0; index < this.tanks.length; index++) {
            FluidTank tank = this.tanks[index];
            if (inQuota(index) && tank.isEmpty()) {
                return tank;
            }
        }
        return null;
    }

    @Override
    public int getTanks() {
        return this.tanks.length;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank) {
        return this.tanks[tank].getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        return this.tanks[tank].getCapacity();
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
        return this.tanks[tank].isFluidValid(stack);
    }

    @Override
    public int fill(FluidStack resource, @NotNull FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        // 先裁剪，这样共享预算的上限作用于整个请求而不是每个罐：
        // 借用他人份额的种类不得越过部件的总量。
        int allowed = this.room.applyAsInt(resource.getAmount());
        if (allowed <= 0) {
            return 0;
        }
        FluidStack request = allowed >= resource.getAmount()
                ? resource : resource.copyWithAmount(allowed);
        if (!this.singleCell.getAsBoolean()) {
            // 多格模式：有多少空位就占多少，一罐接一罐——但只在配额之内。
            int accepted = 0;
            FluidStack remaining = request.copy();
            for (int index = 0; index < this.tanks.length && inQuota(index); index++) {
                if (remaining.isEmpty()) {
                    break;
                }
                int moved = this.tanks[index].fill(remaining, action);
                accepted += moved;
                remaining = remaining.copyWithAmount(remaining.getAmount() - moved);
            }
            return accepted;
        }
        FluidTank tank = admit(request);
        if (tank == null) {
            return 0;
        }
        return tank.fill(request, action);
    }

    @Override
    public @NotNull FluidStack drain(FluidStack resource, @NotNull FluidAction action) {
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        for (FluidTank tank : this.tanks) {
            if (!tank.isEmpty() && tank.getFluid().is(resource.getFluid())) {
                return tank.drain(resource, action);
            }
        }
        return FluidStack.EMPTY;
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) {
        for (FluidTank tank : this.tanks) {
            if (!tank.isEmpty()) {
                return tank.drain(maxDrain, action);
            }
        }
        return FluidStack.EMPTY;
    }

    // ---- 持久化 ----

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (FluidTank tank : this.tanks) {
            if (tank.isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.put(TAG_FLUID, tank.getFluid().save(registries));
            entry.putInt(TAG_AMOUNT, tank.getFluidAmount());
            list.add(entry);
        }
        tag.put(TAG_TANKS, list);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        for (FluidTank tank : this.tanks) {
            tank.setFluid(FluidStack.EMPTY);
        }
        ListTag list = tag.getList(TAG_TANKS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size() && index < this.tanks.length; index++) {
            CompoundTag entry = list.getCompound(index);
            FluidStack stack = FluidStack.parseOptional(registries, entry.getCompound(TAG_FLUID));
            if (stack.isEmpty()) {
                continue;
            }
            // 截断而不信任：等级可能在两次会话之间变小，比新罐容量更大的陈旧数量会显示出
            // 它装不下的量。
            stack.setAmount(Math.min(stack.getAmount(), this.tanks[index].getCapacity()));
            this.tanks[index].setFluid(stack);
        }
    }
}
