package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.UnaryOperator;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;

/**
 * 为依赖可选 mod 的那两个种类创建存储。
 *
 * <p>端口实体把任一存储都持为 {@code Object}，并通过这里去访问那些 mod 的类型，因此没有 Mekanism
 * 或 Thaumcraft 的世界永远不必解析它们的类。</p>
 *
 * <p>这里只留下中立的一层：具体实现在实现侧（{@code impl/common/port}）通过
 * {@link #installBackend(IBackend)} 装进来，本类不点名任何 mod、注册表或实现类。未安装后端时，
 * 所有方法按“没有这个种类”作答——创建返回 {@code null}，读取返回空值，与从前那个 mod 不在场时
 * 的分支完全一致。</p>
 */
public final class GPPortStorages {

    /** 已安装的后端，未安装时为 {@code null}。 */
    @Nullable
    private static volatile IBackend backend;

    private GPPortStorages() {
    }

    /**
     * 安装可选 mod 存储的实现，由模组主类在启动时调用一次。
     *
     * <p>重复安装只是替换同一个引用，因此幂等；传 {@code null} 会退回“这个种类不存在”的行为，
     * 便于测试。</p>
     *
     * @param backend 实现，允许为 {@code null}
     */
    public static void installBackend(@Nullable IBackend backend) {
        GPPortStorages.backend = backend;
    }

    /** 当前安装的后端，未安装时为 {@code null}。 */
    @Nullable
    private static IBackend backend() {
        return backend;
    }

    /** 漏斗用的化学品 handler，未安装 Mekanism 时为 {@code null}。 */
    @Nullable
    public static Object createChemical(int tanks, long tankCapacity, BooleanSupplier singleCell,
                                        Runnable changedHook) {
        IBackend installed = backend();
        return installed == null ? null
                : installed.createChemical(tanks, tankCapacity, singleCell, changedHook);
    }

    /**
     * 储罐用的源质容器，未安装 Thaumcraft 时为 {@code null}。
     *
     * <p>多出的两个供给器是端口的穿透开关与方向：吸引只会在激活时宣告，输出时则取反。以供给器而非
     * 数值传入，因此切换开关会在下一个 tick 就生效。</p>
     */
    @Nullable
    public static Object createEssentia(int tanks, int tankCapacity, BooleanSupplier singleCell,
                                        BooleanSupplier active, BooleanSupplier output,
                                        Runnable changedHook) {
        IBackend installed = backend();
        return installed == null ? null
                : installed.createEssentia(tanks, tankCapacity, singleCell, active, output, changedHook);
    }

    /**
     * 限制化学品漏斗可用多少个储罐。
     *
     * <p>在这里转发，而不是交给调用方：具体类位于 mod 检查之后，因此由后端点名它，才能让未装该 mod
     * 的世界不去加载它。</p>
     */
    public static void setChemicalQuota(@Nullable Object storage, IntSupplier quota) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.setChemicalQuota(storage, quota);
        }
    }

    /** 同上，用于源质储罐。 */
    public static void setEssentiaQuota(@Nullable Object storage, IntSupplier quota) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.setEssentiaQuota(storage, quota);
        }
    }

    /** 限制单次化学品请求量，供在种类之间共享字节预算的端口使用。 */
    public static void setChemicalRoom(@Nullable Object storage,
                                       UnaryOperator<Long> room) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.setChemicalRoom(storage, room);
        }
    }

    /** 同上，用于源质储罐。 */
    public static void setEssentiaRoom(@Nullable Object storage,
                                       IntUnaryOperator room) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.setEssentiaRoom(storage, room);
        }
    }

    // ---- 实体需要的四个操作，各自转发给后端 ----

    public static CompoundTag saveChemical(@Nullable Object storage, HolderLookup.Provider registries) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? new CompoundTag() : installed.saveChemical(storage, registries);
    }

    public static void loadChemical(@Nullable Object storage, CompoundTag tag,
                                    HolderLookup.Provider registries) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.loadChemical(storage, tag, registries);
        }
    }

    public static List<GPRecipeStack> chemicalContents(@Nullable Object storage) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? List.of() : installed.chemicalContents(storage);
    }

    public static CompoundTag saveEssentia(@Nullable Object storage, HolderLookup.Provider registries) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? new CompoundTag() : installed.saveEssentia(storage, registries);
    }

    public static void loadEssentia(@Nullable Object storage, CompoundTag tag,
                                    HolderLookup.Provider registries) {
        IBackend installed = backend();
        if (storage != null && installed != null) {
            installed.loadEssentia(storage, tag, registries);
        }
    }

    public static List<GPRecipeStack> essentiaContents(@Nullable Object storage) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? List.of() : installed.essentiaContents(storage);
    }

    // ---- 按种类进出数量，供消耗与产出它们的机器使用 ----

    /** 端口持有某种要素多少，未安装 Thaumcraft 时为 0。 */
    public static long essentiaAmount(@Nullable Object storage, ResourceLocation aspect) {
        IBackend installed = backend();
        return storage == null || installed == null ? 0L : installed.essentiaAmount(storage, aspect);
    }

    /**
     * 取走至多 {@code amount} 的某种要素。
     *
     * @return 实际取走的量
     */
    public static long takeEssentia(@Nullable Object storage, ResourceLocation aspect, long amount) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.takeEssentia(storage, aspect, amount);
    }

    /**
     * 加入至多 {@code amount} 的某种要素。
     *
     * @return 实际接受的量
     */
    public static long addEssentia(@Nullable Object storage, ResourceLocation aspect, long amount) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.addEssentia(storage, aspect, amount);
    }

    /**
     * 该端口还能再接受多少某种要素。
     *
     * <p>在合成开始前询问，这样满罐会让机器停住，而不是消耗掉一份成品会被销毁的配方。</p>
     */
    public static long essentiaRoom(@Nullable Object storage, ResourceLocation aspect, long wanted) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.essentiaRoom(storage, aspect, wanted);
    }

    /**
     * 端口当前持有的要素列表，使激活的端口可以逐个遍历它们。
     *
     * <p>源质按要素而不是按槽位寻址，所以穿透在向邻居提供任何内容之前，需要先拿到里面有什么的列表。</p>
     */
    public static List<ResourceLocation> essentiaAspects(@Nullable Object storage) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? List.of() : installed.essentiaAspects(storage);
    }

    /**
     * 在本端口与它前方的方块之间搬运源质。
     *
     * <p>放在这里而不是放进端口实体，是为了让 Thaumcraft 的类型留在后端之后，未装该 mod 的世界永远
     * 不会链接到它们。一次一种要素，至多 {@code amount}，方向由 {@code input} 指定。</p>
     *
     * @return 实际搬运的量
     */
    public static long reachEssentia(@Nullable Object ours, ResourceLocation aspect, int amount,
                                     Level level, BlockPos target,
                                     Direction side, boolean input) {
        IBackend installed = backend();
        return installed == null ? 0L
                : installed.reachEssentia(ours, aspect, amount, level, target, side, input);
    }

    /** 端口前方那方块持有的要素，使输入端口知道该索取什么。 */
    public static List<ResourceLocation> neighbourEssentiaAspects(Level level,
                                                                  BlockPos target,
                                                                  Direction side) {
        IBackend installed = backend();
        return installed == null ? List.of()
                : installed.neighbourEssentiaAspects(level, target, side);
    }

    /** 端口持有某种化学品多少，未安装 Mekanism 时为 0。 */
    public static long chemicalAmount(@Nullable Object storage, ResourceLocation chemical) {
        IBackend installed = backend();
        return storage == null || installed == null ? 0L : installed.chemicalAmount(storage, chemical);
    }

    /**
     * 取走至多 {@code amount} 的某种化学品。
     *
     * @return 实际取走的量
     */
    public static long takeChemical(@Nullable Object storage, ResourceLocation chemical, long amount) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.takeChemical(storage, chemical, amount);
    }

    /**
     * 加入至多 {@code amount} 的某种化学品。
     *
     * @return 实际接受的量
     */
    public static long addChemical(@Nullable Object storage, ResourceLocation chemical, long amount) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.addChemical(storage, chemical, amount);
    }

    /** 该端口还能再接受多少某种化学品，最多 {@code wanted}。 */
    public static long chemicalRoom(@Nullable Object storage, ResourceLocation chemical, long wanted) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? 0L : installed.chemicalRoom(storage, chemical, wanted);
    }

    /** 端口当前持有的化学品，使激活的漏斗可以逐个提供它们。 */
    public static List<ResourceLocation> chemicalIds(@Nullable Object storage) {
        IBackend installed = backend();
        return storage == null || installed == null
                ? List.of() : installed.chemicalIds(storage);
    }

    /**
     * 在本端口与它前方的方块之间搬运至多 {@code amount} 的单一化学品。
     *
     * <p>放在这里的理由与源质那部分相同：Mekanism 的类型留在后端之后，未装该 mod 的世界永远不会
     * 链接到它们。</p>
     *
     * @return 实际搬运的量
     */
    public static long reachChemical(@Nullable Object ours, ResourceLocation chemical, long amount,
                                     Level level, BlockPos target, Direction side, boolean input) {
        IBackend installed = backend();
        return installed == null ? 0L
                : installed.reachChemical(ours, chemical, amount, level, target, side, input);
    }

    /** 漏斗前方那方块持有的化学品，使输入端知道该索取什么。 */
    public static List<ResourceLocation> neighbourChemicalIds(Level level, BlockPos target, Direction side) {
        IBackend installed = backend();
        return installed == null ? List.of()
                : installed.neighbourChemicalIds(level, target, side);
    }
}
