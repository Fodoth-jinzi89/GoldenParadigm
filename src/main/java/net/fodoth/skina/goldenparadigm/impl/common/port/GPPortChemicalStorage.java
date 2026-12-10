package net.fodoth.skina.goldenparadigm.impl.common.port;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/**
 * 化学品漏斗背后的储罐，并在入口处强制执行堆叠模式。
 *
 * <p>{@code GPPortFluidStorage} 的镜像：两种模式回答的是同一个问题——单一化学品能否占满整个漏斗？
 * ——推理过程写在那里。它之所以是独立的类而不是共用一个，是因为两种能力除了这个形状之外毫无共同点：
 * {@code ChemicalStack} 的数量是 {@code long}，并以注册表 holder 寻址，而 {@code FluidStack}
 * 的数量是 {@code int}，以 {@code Fluid} 寻址。</p>
 *
 * <p>放在实现包（{@code impl/common/port}）里：在端口实体无条件加载的类里点名 {@code ChemicalStack}，
 * 会让“没有 Mekanism 的世界”在类加载时就失败。</p>
 */
public class GPPortChemicalStorage implements IChemicalHandler {

    private static final String TAG_TANKS = "Tanks";
    private static final String TAG_CHEMICAL = "Chemical";
    private static final String TAG_AMOUNT = "Amount";

    private final ChemicalStack[] tanks;
    private final long tankCapacity;
    /** 实时从端口读取，因此切换开关会立刻作用于下一次插入。 */
    private final BooleanSupplier singleCell;
    /** 可用的储罐数量。实时读取，因此切换开关永远不必重建这个存储。 */
    private IntSupplier quota = () -> Integer.MAX_VALUE;
    /** 一次请求实际最多能被取走多少。参见流体存储的 {@code room}。 */
    private UnaryOperator<Long> room = wanted -> wanted;
    private Runnable changedHook = () -> {
    };

    public GPPortChemicalStorage(int tankCount, long tankCapacity, BooleanSupplier singleCell) {
        this.tanks = new ChemicalStack[Math.max(1, tankCount)];
        Arrays.fill(this.tanks, ChemicalStack.EMPTY);
        this.tankCapacity = tankCapacity;
        this.singleCell = singleCell;
    }

    /**
     * 限制本存储可以使用的储罐数量。
     *
     * <p>每次写入时询问，而不是在构造时确定，这样玩家的开关无需替换存储对象就能生效——
     * 这正是让外部引用保持有效的原因。</p>
     */
    public void setQuota(IntSupplier quota) {
        this.quota = quota;
    }

    /** 限制本存储一次请求最多能取走多少，供共享预算的端口使用。 */
    public void setRoom(UnaryOperator<Long> room) {
        this.room = room;
    }

    /** 某个储罐下标是否在配额之内。 */
    private boolean inQuota(int tank) {
        return tank < this.quota.getAsInt();
    }

    public void setChangedHook(Runnable hook) {
        this.changedHook = hook;
    }

    public long totalAmount() {
        long total = 0L;
        for (ChemicalStack tank : this.tanks) {
            total += tank.getAmount();
        }
        return total;
    }

    public int tankCount() {
        return this.tanks.length;
    }

    /** 非空的储罐，供窗口显示使用。 */
    public List<ChemicalStack> contents() {
        List<ChemicalStack> out = new ArrayList<>();
        for (ChemicalStack tank : this.tanks) {
            if (!tank.isEmpty()) {
                out.add(tank);
            }
        }
        return out;
    }

    /**
     * 该漏斗的内容，作为端口窗口可以列出的行。
     *
     * <p>在这里构建而不是交给窗口：一行需要化学品的注册表 id，而这一转换属于已经会说 Mekanism
     * 类型的类。</p>
     */
    public List<GPRecipeStack> windowContents() {
        List<GPRecipeStack> rows = new ArrayList<>();
        for (ChemicalStack tank : this.tanks) {
            if (tank.isEmpty()) {
                continue;
            }
            ResourceLocation id = tank.getChemicalHolder().unwrapKey()
                    .map(ResourceKey::location).orElse(null);
            if (id == null) {
                continue;
            }
            rows.add(new GPRecipeStack(GPRecipeStackKind.CHEMICAL, id, tank.getAmount(),
                    null));
        }
        return rows;
    }

    /**
     * 该化学品被允许进入的储罐，必须拒绝时为 {@code null}。
     *
     * <p>规则与流体舱室相同：已经在装该化学品的罐总能接受更多；在单格模式下别的罐都不会接受，
     * 因此第二种化学品不会被先占满整个漏斗的第一种挤出去。</p>
     */
    @Nullable
    private Integer admit(ChemicalStack resource) {
        for (int index = 0; index < this.tanks.length; index++) {
            ChemicalStack tank = this.tanks[index];
            if (inQuota(index) && !tank.isEmpty() && ChemicalStack.isSameChemical(tank, resource)) {
                return index;
            }
        }
        if (!this.singleCell.getAsBoolean()) {
            for (int index = 0; index < this.tanks.length; index++) {
                if (inQuota(index) && this.tanks[index].getAmount() < this.tankCapacity) {
                    return index;
                }
            }
            return null;
        }
        for (int index = 0; index < this.tanks.length; index++) {
            if (inQuota(index) && this.tanks[index].isEmpty()) {
                return index;
            }
        }
        return null;
    }

    @Override
    public int getChemicalTanks() {
        return this.tanks.length;
    }

    @Override
    public @NotNull ChemicalStack getChemicalInTank(int tank) {
        return this.tanks[tank];
    }

    @Override
    public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) {
        this.tanks[tank] = stack;
        this.changedHook.run();
    }

    @Override
    public long getChemicalTankCapacity(int tank) {
        return this.tankCapacity;
    }

    @Override
    public boolean isValid(int tank, ChemicalStack stack) {
        return !stack.isEmpty();
    }

    @Override
    public @NotNull ChemicalStack insertChemical(int tank, ChemicalStack stack, @NotNull Action action) {
        if (stack.isEmpty()) {
            return ChemicalStack.EMPTY;
        }
        // 该罐里装着不同的化学品时直接拒绝这次插入，而不是悄悄替换掉里面的东西。
        ChemicalStack existing = this.tanks[tank];
        if (!existing.isEmpty() && !ChemicalStack.isSameChemical(existing, stack)) {
            return stack;
        }
        long room = this.tankCapacity - existing.getAmount();
        if (room <= 0) {
            return stack;
        }
        long moved = Math.min(room, stack.getAmount());
        long left = stack.getAmount() - moved;
        if (action.execute()) {
            this.tanks[tank] = stack.copyWithAmount(existing.getAmount() + moved);
            this.changedHook.run();
        }
        return left <= 0 ? ChemicalStack.EMPTY : stack.copyWithAmount(left);
    }

    @Override
    public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) {
        ChemicalStack existing = this.tanks[tank];
        if (existing.isEmpty() || amount <= 0) {
            return ChemicalStack.EMPTY;
        }
        long taken = Math.min(amount, existing.getAmount());
        ChemicalStack out = existing.copyWithAmount(taken);
        if (action.execute()) {
            long left = existing.getAmount() - taken;
            this.tanks[tank] = left <= 0 ? ChemicalStack.EMPTY : existing.copyWithAmount(left);
            this.changedHook.run();
        }
        return out;
    }

    /**
     * 本端口持有多少某种化学品，按游戏 id 计。
     *
     * <p>机器寻址化学品的方式与配方文件相同，所以它们传的是 id；这里把它还原成储罐持有的堆叠。</p>
     */
    public long amountOf(ResourceLocation id) {
        ChemicalStack wanted = byId(id);
        if (wanted.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (ChemicalStack tank : this.tanks) {
            if (!tank.isEmpty() && ChemicalStack.isSameChemical(tank, wanted)) {
                total += tank.getAmount();
            }
        }
        return total;
    }

    /**
     * 当前持有的化学品，以游戏 id 表示。
     *
     * <p>激活的漏斗会遍历这张列表，把内容提供给邻居，方式与流体舱室遍历自己的储罐相同。</p>
     */
    public List<ResourceLocation> chemicalIds() {
        List<ResourceLocation> ids = new ArrayList<>();
        for (ChemicalStack tank : this.tanks) {
            if (tank.isEmpty()) {
                continue;
            }
            ResourceLocation id = tank.getChemicalHolder().unwrapKey()
                    .map(ResourceKey::location).orElse(null);
            if (id != null && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * 取走至多 {@code amount} 的某种化学品，按游戏 id 指定。
     *
     * @return 实际取走的量
     */
    public long extractById(ResourceLocation id, long amount) {
        ChemicalStack wanted = byId(id);
        if (wanted.isEmpty() || amount <= 0) {
            return 0L;
        }
        long taken = 0L;
        long remaining = amount;
        for (int index = 0; index < this.tanks.length && remaining > 0; index++) {
            if (this.tanks[index].isEmpty()
                    || !ChemicalStack.isSameChemical(this.tanks[index], wanted)) {
                continue;
            }
            ChemicalStack out = extractChemical(index, remaining, Action.EXECUTE);
            taken += out.getAmount();
            remaining -= out.getAmount();
        }
        return taken;
    }

    /**
     * 加入至多 {@code amount} 的某种化学品，按游戏 id 指定。
     *
     * @return 实际接受的量
     */
    public long insertById(ResourceLocation id, long amount) {
        ChemicalStack wanted = byId(id);
        if (wanted.isEmpty() || amount <= 0) {
            return 0L;
        }
        ChemicalStack remaining = insertChemical(wanted.copyWithAmount(amount), Action.EXECUTE);
        return amount - remaining.getAmount();
    }

    /**
     * 本端口还能再接受多少某种化学品，上限为 {@code wanted}。
     *
     * <p>沿用 {@link #insertChemical(ChemicalStack, Action)} 相同的储罐顺序，因此预测不会许诺
     * 随后插入会拒绝的空间。</p>
     */
    public long roomFor(ResourceLocation id, long wanted) {
        ChemicalStack wantedStack = byId(id);
        if (wantedStack.isEmpty() || wanted <= 0) {
            return 0L;
        }
        long room = 0L;
        boolean started = false;
        for (int index = 0; index < this.tanks.length && room < wanted && inQuota(index); index++) {
            ChemicalStack tank = this.tanks[index];
            boolean same = !tank.isEmpty() && ChemicalStack.isSameChemical(tank, wantedStack);
            boolean free = tank.isEmpty();
            if (same) {
                room += this.tankCapacity - tank.getAmount();
                started = true;
            } else if (!started && free && !this.singleCell.getAsBoolean()) {
                room += this.tankCapacity;
                started = true;
            }
        }
        return Math.min(room, wanted);
    }

    /** 某个 id 所指化学品的一单位堆叠；该 id 不对应任何化学品时为 {@code EMPTY}。 */
    private static ChemicalStack byId(ResourceLocation id) {
        // 化学品住在 Mekanism 自己的注册表里，而不是原版注册表，所以要到那里解析。
        // holder 为空表示这个世界没有这种化学品。
        return MekanismAPI.CHEMICAL_REGISTRY.getHolder(id)
                .map(holder -> new ChemicalStack(holder, 1L))
                .orElse(ChemicalStack.EMPTY);
    }

    /**
     * handler 的整漏斗插入，堆叠模式正是在这里生效。
     *
     * <p>Mekanism 的默认实现会不理会模式，直接按顺序遍历储罐；这个实现先询问 {@link #admit}，
     * 因此单格行为对管道和机器同样成立。</p>
     */
    @Override
    public @NotNull ChemicalStack insertChemical(ChemicalStack stack, @NotNull Action action) {
        if (stack.isEmpty()) {
            return ChemicalStack.EMPTY;
        }
        if (!this.singleCell.getAsBoolean()) {
            // 先裁剪，这样借用他人份额的种类无法越过部件的总量。
            long allowed = this.room.apply(stack.getAmount());
            if (allowed <= 0) {
                return stack;
            }
            ChemicalStack request = allowed >= stack.getAmount()
                    ? stack : stack.copyWithAmount(allowed);
            ChemicalStack remaining = request.copy();
            for (int index = 0; index < this.tanks.length && inQuota(index) && !remaining.isEmpty(); index++) {
                remaining = insertChemical(index, remaining, action);
            }
            return remaining;
        }
        Integer tank = admit(stack);
        if (tank == null) {
            return stack;
        }
        return insertChemical(tank, stack, action);
    }

    // ---- 持久化 ----

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (ChemicalStack tank : this.tanks) {
            if (tank.isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.put(TAG_CHEMICAL, tank.save(registries));
            entry.putLong(TAG_AMOUNT, tank.getAmount());
            list.add(entry);
        }
        tag.put(TAG_TANKS, list);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        Arrays.fill(this.tanks, ChemicalStack.EMPTY);
        ListTag list = tag.getList(TAG_TANKS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size() && index < this.tanks.length; index++) {
            CompoundTag entry = list.getCompound(index);
            ChemicalStack stack = ChemicalStack.parseOptional(registries, entry.getCompound(TAG_CHEMICAL));
            if (stack.isEmpty()) {
                continue;
            }
            // 截断而不信任，方式与流体舱室对缩小的储罐所做的相同。
            long amount = Math.min(entry.getLong(TAG_AMOUNT), this.tankCapacity);
            this.tanks[index] = stack.copyWithAmount(amount);
        }
    }
}
