package net.fodoth.skina.goldenparadigm.multiblock.port;

import net.fodoth.skina.goldenparadigm.multiblock.port.compat.GPPortChemicalStorage;
import net.fodoth.skina.goldenparadigm.multiblock.port.compat.GPPortEssentiaStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.EssentiaCapabilities;
import thaumcraft.api.aspects.IEssentiaTransport;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack;
import java.util.ArrayList;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.UnaryOperator;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;

/**
 * 为依赖可选 mod 的那两个种类创建存储。
 *
 * <p>端口实体把任一存储都持为 {@code Object}，并通过这里去访问那些 mod 的类型，因此没有 Mekanism
 * 或 Thaumcraft 的世界永远不必解析它们的类。</p>
 *
 * <p>所有点名某个 mod 类型的东西都放在嵌套类里。一个类会在首个触碰它的方法运行时才被解析，而那些
 * 方法只会在其上方的 mod 检查通过之后才运行——这正是让无关的世界不会连带加载这个世界的原因。</p>
 */
public final class GPPortStorages {

    private static final String MEKANISM = "mekanism";
    private static final String THAUMCRAFT = "thaumcraft";

    private GPPortStorages() {
    }

    /** 漏斗用的化学品 handler，未安装 Mekanism 时为 {@code null}。 */
    @Nullable
    public static Object createChemical(int tanks, long tankCapacity, BooleanSupplier singleCell,
                                        Runnable changedHook) {
        if (!ModList.get().isLoaded(MEKANISM)) {
            return null;
        }
        return MekanismBridge.create(tanks, tankCapacity, singleCell, changedHook);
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
        if (!ModList.get().isLoaded(THAUMCRAFT)) {
            return null;
        }
        return ThaumcraftBridge.create(tanks, tankCapacity, singleCell, active, output, changedHook);
    }

    /**
     * 限制化学品漏斗可用多少个储罐。
     *
     * <p>在这里转发，而不是交给调用方：具体类位于 mod 检查之后，因此由这里点名它，才能让未装该 mod
     * 的世界不去加载它。</p>
     */
    public static void setChemicalQuota(@Nullable Object storage, IntSupplier quota) {
        if (storage != null) {
            MekanismBridge.setQuota(storage, quota);
        }
    }

    /** 同上，用于源质储罐。 */
    public static void setEssentiaQuota(@Nullable Object storage, IntSupplier quota) {
        if (storage != null) {
            ThaumcraftBridge.setQuota(storage, quota);
        }
    }

    /** 限制单次化学品请求量，供在种类之间共享字节预算的端口使用。 */
    public static void setChemicalRoom(@Nullable Object storage,
                                       UnaryOperator<Long> room) {
        if (storage != null) {
            MekanismBridge.setRoom(storage, room);
        }
    }

    /** 同上，用于源质储罐。 */
    public static void setEssentiaRoom(@Nullable Object storage,
                                       IntUnaryOperator room) {
        if (storage != null) {
            ThaumcraftBridge.setRoom(storage, room);
        }
    }

    // ---- 实体需要的四个操作，各自转发给对应的桥接类 ----

    public static CompoundTag saveChemical(@Nullable Object storage, HolderLookup.Provider registries) {
        return storage == null ? new CompoundTag() : MekanismBridge.save(storage, registries);
    }

    public static void loadChemical(@Nullable Object storage, CompoundTag tag,
                                    HolderLookup.Provider registries) {
        if (storage != null) {
            MekanismBridge.load(storage, tag, registries);
        }
    }

    public static List<GPReactionStack> chemicalContents(@Nullable Object storage) {
        return storage == null ? List.of() : MekanismBridge.contents(storage);
    }

    public static CompoundTag saveEssentia(@Nullable Object storage, HolderLookup.Provider registries) {
        return storage == null ? new CompoundTag() : ThaumcraftBridge.save(storage, registries);
    }

    public static void loadEssentia(@Nullable Object storage, CompoundTag tag,
                                    HolderLookup.Provider registries) {
        if (storage != null) {
            ThaumcraftBridge.load(storage, tag, registries);
        }
    }

    public static List<GPReactionStack> essentiaContents(@Nullable Object storage) {
        return storage == null ? List.of() : ThaumcraftBridge.contents(storage);
    }

    // ---- 按种类进出数量，供消耗与产出它们的机器使用 ----

    /** 端口持有某种要素多少，未安装 Thaumcraft 时为 0。 */
    public static long essentiaAmount(@Nullable Object storage, ResourceLocation aspect) {
        return storage == null ? 0L : ThaumcraftBridge.amount(storage, aspect);
    }

    /**
     * 取走至多 {@code amount} 的某种要素。
     *
     * @return 实际取走的量
     */
    public static long takeEssentia(@Nullable Object storage, ResourceLocation aspect, long amount) {
        return storage == null ? 0L : ThaumcraftBridge.take(storage, aspect, amount);
    }

    /**
     * 加入至多 {@code amount} 的某种要素。
     *
     * @return 实际接受的量
     */
    public static long addEssentia(@Nullable Object storage, ResourceLocation aspect, long amount) {
        return storage == null ? 0L : ThaumcraftBridge.add(storage, aspect, amount);
    }

    /**
     * 该端口还能再接受多少某种要素。
     *
     * <p>在合成开始前询问，这样满罐会让机器停住，而不是消耗掉一份成品会被销毁的配方。</p>
     */
    public static long essentiaRoom(@Nullable Object storage, ResourceLocation aspect, long wanted) {
        return storage == null ? 0L : ThaumcraftBridge.room(storage, aspect, wanted);
    }

    /**
     * 端口当前持有的要素列表，使激活的端口可以逐个遍历它们。
     *
     * <p>源质按要素而不是按槽位寻址，所以穿透在向邻居提供任何内容之前，需要先拿到里面有什么的列表。</p>
     */
    public static List<ResourceLocation> essentiaAspects(@Nullable Object storage) {
        return storage == null ? List.of() : ThaumcraftBridge.aspects(storage);
    }

    /**
     * 在本端口与它前方的方块之间搬运源质。
     *
     * <p>放在这里而不是放进端口实体，是为了让 Thaumcraft 的类型留在 {@link ThaumcraftBridge} 之后，
     * 未装该 mod 的世界永远不会链接到它们。一次一种要素，至多 {@code budget}，方向由 {@code input}
     * 指定。</p>
     *
     * @return 实际搬运的量
     */
    public static long reachEssentia(@Nullable Object ours, ResourceLocation aspect, int amount,
                                     Level level, BlockPos target,
                                     Direction side, boolean input) {
        return ThaumcraftBridge.reach(ours, aspect, amount, level, target, side, input);
    }

    /** 端口前方那方块持有的要素，使输入端口知道该索取什么。 */
    public static List<ResourceLocation> neighbourEssentiaAspects(Level level,
                                                                  BlockPos target,
                                                                  Direction side) {
        return ThaumcraftBridge.neighbourAspects(level, target, side);
    }

    /** 端口持有某种化学品多少，未安装 Mekanism 时为 0。 */
    public static long chemicalAmount(@Nullable Object storage, ResourceLocation chemical) {
        return storage == null ? 0L : MekanismBridge.amount(storage, chemical);
    }

    /**
     * 取走至多 {@code amount} 的某种化学品。
     *
     * @return 实际取走的量
     */
    public static long takeChemical(@Nullable Object storage, ResourceLocation chemical, long amount) {
        return storage == null ? 0L : MekanismBridge.take(storage, chemical, amount);
    }

    /**
     * 加入至多 {@code amount} 的某种化学品。
     *
     * @return 实际接受的量
     */
    public static long addChemical(@Nullable Object storage, ResourceLocation chemical, long amount) {
        return storage == null ? 0L : MekanismBridge.add(storage, chemical, amount);
    }

    /** 该端口还能再接受多少某种化学品，最多 {@code wanted}。 */
    public static long chemicalRoom(@Nullable Object storage, ResourceLocation chemical, long wanted) {
        return storage == null ? 0L : MekanismBridge.room(storage, chemical, wanted);
    }

    /** 端口当前持有的化学品，使激活的漏斗可以逐个提供它们。 */
    public static List<ResourceLocation> chemicalIds(@Nullable Object storage) {
        return storage == null ? List.of() : MekanismBridge.ids(storage);
    }

    /**
     * 在本端口与它前方的方块之间搬运至多 {@code amount} 的单一化学品。
     *
     * <p>放在这里的理由与源质那部分相同：Mekanism 的类型留在 {@link MekanismBridge} 之后，
     * 未装该 mod 的世界永远不会链接到它们。</p>
     *
     * @return 实际搬运的量
     */
    public static long reachChemical(@Nullable Object ours, ResourceLocation chemical, long amount,
                                     Level level, BlockPos target, Direction side, boolean input) {
        return MekanismBridge.reach(ours, chemical, amount, level, target, side, input);
    }

    /** 漏斗前方那方块持有的化学品，使输入端知道该索取什么。 */
    public static List<ResourceLocation> neighbourChemicalIds(Level level, BlockPos target, Direction side) {
        return MekanismBridge.neighbourIds(level, target, side);
    }

    /** 只有在确认 Mekanism 已加载后才会被解析。 */
    private static final class MekanismBridge {
        private static Object create(int tanks, long tankCapacity, BooleanSupplier singleCell,
                                     Runnable changedHook) {
            var storage = new GPPortChemicalStorage(
                    tanks, tankCapacity, singleCell);
            storage.setChangedHook(changedHook);
            return storage;
        }

        private static void setQuota(Object storage, IntSupplier quota) {
            ((GPPortChemicalStorage) storage).setQuota(quota);
        }

        private static void setRoom(Object storage, UnaryOperator<Long> room) {
            ((GPPortChemicalStorage) storage).setRoom(room);
        }

        private static CompoundTag save(Object storage, HolderLookup.Provider registries) {
            return ((GPPortChemicalStorage) storage)
                    .save(registries);
        }

        private static void load(Object storage, CompoundTag tag, HolderLookup.Provider registries) {
            ((GPPortChemicalStorage) storage)
                    .load(tag, registries);
        }

        private static List<GPReactionStack> contents(Object storage) {
            return ((GPPortChemicalStorage) storage)
                    .windowContents();
        }

        private static long amount(Object storage, ResourceLocation chemical) {
            return ((GPPortChemicalStorage) storage)
                    .amountOf(chemical);
        }

        private static long take(Object storage, ResourceLocation chemical, long amount) {
            return ((GPPortChemicalStorage) storage)
                    .extractById(chemical, amount);
        }

        private static long add(Object storage, ResourceLocation chemical, long amount) {
            return ((GPPortChemicalStorage) storage)
                    .insertById(chemical, amount);
        }

        private static long room(Object storage, ResourceLocation chemical, long wanted) {
            return ((GPPortChemicalStorage) storage)
                    .roomFor(chemical, wanted);
        }

        private static List<ResourceLocation> ids(Object storage) {
            return ((GPPortChemicalStorage) storage).chemicalIds();
        }

        /** 邻居在该面暴露的化学品。 */
        private static List<ResourceLocation> neighbourIds(Level level, BlockPos target, Direction side) {
            IChemicalHandler handler = level.getCapability(
                    Capabilities.CHEMICAL.block(), target, side);
            if (handler == null) {
                return List.of();
            }
            List<ResourceLocation> out = new ArrayList<>();
            for (int tank = 0; tank < handler.getChemicalTanks(); tank++) {
                ChemicalStack stack = handler.getChemicalInTank(tank);
                if (stack.isEmpty()) {
                    continue;
                }
                ResourceLocation id = stack.getChemicalHolder().unwrapKey()
                        .map(ResourceKey::location).orElse(null);
                if (id != null && !out.contains(id)) {
                    out.add(id);
                }
            }
            return out;
        }

        /** 按 {@code input} 指定的方向搬运至多 {@code amount} 的单一化学品。 */
        private static long reach(Object ours, ResourceLocation chemical, long amount,
                                  Level level, BlockPos target, Direction side, boolean input) {
            if (ours == null || amount <= 0) {
                return 0L;
            }
            IChemicalHandler handler = level.getCapability(
                    Capabilities.CHEMICAL.block(), target, side);
            if (handler == null) {
                return 0L;
            }
            GPPortChemicalStorage storage = (GPPortChemicalStorage) ours;
            if (input) {
                long room = storage.roomFor(chemical, amount);
                if (room <= 0) {
                    return 0L;
                }
                // 拉取：向邻居索取这一份，在这里试着放入，然后只记下真正落地的部分。
                ChemicalStack wanted = byChemicalId(chemical, Math.min(room, amount));
                if (wanted.isEmpty()) {
                    return 0L;
                }
                ChemicalStack drained = handler.extractChemical(wanted, Action.EXECUTE);
                if (drained.isEmpty()) {
                    return 0L;
                }
                long inserted = storage.insertById(chemical, drained.getAmount());
                long unused = drained.getAmount() - inserted;
                if (unused > 0 && inserted > 0) {
                    // 把储罐拒收的部分还回去，而不是让它消失。
                    handler.insertChemical(drained.copyWithAmount(unused), Action.EXECUTE);
                }
                return inserted;
            }
            long held = storage.amountOf(chemical);
            if (held <= 0) {
                return 0L;
            }
            long moved = Math.min(held, amount);
            ChemicalStack wanted = byChemicalId(chemical, moved);
            if (wanted.isEmpty()) {
                return 0L;
            }
            ChemicalStack accepted = handler.insertChemical(wanted, Action.EXECUTE);
            long taken = moved - accepted.getAmount();
            if (taken <= 0) {
                return 0L;
            }
            return storage.extractById(chemical, taken);
        }

        /** 某个 id 所指化学品的一堆，数量至多 {@code amount}。 */
        private static ChemicalStack byChemicalId(ResourceLocation id, long amount) {
            return MekanismAPI.CHEMICAL_REGISTRY.getHolder(id)
                    .map(holder -> new ChemicalStack(holder, amount))
                    .orElse(ChemicalStack.EMPTY);
        }
    }

    /** 只有在确认 Thaumcraft 已加载后才会被解析。 */
    private static final class ThaumcraftBridge {
        private static Object create(int tanks, int tankCapacity, BooleanSupplier singleCell,
                                     BooleanSupplier active, BooleanSupplier output,
                                     Runnable changedHook) {
            var storage = new GPPortEssentiaStorage(
                    tanks, tankCapacity, singleCell, active, output);
            storage.setChangedHook(changedHook);
            return storage;
        }

        private static void setQuota(Object storage, IntSupplier quota) {
            ((GPPortEssentiaStorage) storage).setQuota(quota);
        }

        private static void setRoom(Object storage, IntUnaryOperator room) {
            ((GPPortEssentiaStorage) storage).setRoom(room);
        }

        private static CompoundTag save(Object storage, HolderLookup.Provider registries) {
            return ((GPPortEssentiaStorage) storage)
                    .save(registries);
        }

        private static void load(Object storage, CompoundTag tag, HolderLookup.Provider registries) {
            ((GPPortEssentiaStorage) storage)
                    .load(tag, registries);
        }

        private static List<GPReactionStack> contents(Object storage) {
            return ((GPPortEssentiaStorage) storage)
                    .windowContents();
        }

        private static long amount(Object storage, ResourceLocation aspect) {
            return ((GPPortEssentiaStorage) storage)
                    .amountOf(aspect);
        }

        private static long take(Object storage, ResourceLocation aspect, long amount) {
            return ((GPPortEssentiaStorage) storage)
                    .takeById(aspect, amount);
        }

        private static long add(Object storage, ResourceLocation aspect, long amount) {
            return ((GPPortEssentiaStorage) storage)
                    .addById(aspect, amount);
        }

        private static long room(Object storage, ResourceLocation aspect, long wanted) {
            return ((GPPortEssentiaStorage) storage)
                    .roomFor(aspect, wanted);
        }

        private static List<ResourceLocation> aspects(Object storage) {
            return ((GPPortEssentiaStorage) storage)
                    .aspectIds();
        }

        /**
         * 邻居持有的要素。
         *
         * <p>通过 {@code IEssentiaTransport.getEssentiaType} 读取，它报告可连接容器在该面上提供的那
         * 一种要素；暴露多种要素的邻居仍只会报告第一种，而循环会在每次成功拉取之后继续询问。</p>
         */
        private static List<ResourceLocation> neighbourAspects(Level level,
                                                               BlockPos target,
                                                               Direction side) {
            IEssentiaTransport transport =
                    EssentiaCapabilities.find(level, target, side);
            if (transport == null || !transport.isConnectable(side)
                    || !transport.canOutputTo(side)) {
                return List.of();
            }
            ResourceLocation id = aspectId(transport.getEssentiaType(side));
            return id == null ? List.of() : List.of(id);
        }

        private static ResourceLocation aspectId(Aspect aspect) {
            return aspect == null ? null
                    : ResourceLocation.fromNamespaceAndPath("thaumcraft", aspect.getTag());
        }

        /** 按 {@code input} 指定的方向搬运至多 {@code amount} 的单一要素。 */
        private static long reach(Object ours, ResourceLocation aspect, int amount,
                                  Level level, BlockPos target,
                                  Direction side, boolean input) {
            if (ours == null || amount <= 0) {
                return 0L;
            }
            GPPortEssentiaStorage storage = (GPPortEssentiaStorage) ours;
            Aspect resolved = Aspect.getAspect(aspect.getPath());
            if (resolved == null) {
                return 0L;
            }

            IEssentiaTransport transport = EssentiaCapabilities.find(level, target, side);
            if (transport == null || !transport.isConnectable(side)) {
                return 0L;
            }
            if (input) {
                // 拉取：只从在该面上提供内容的邻居取。
                if (!transport.canOutputTo(side)) {
                    return 0L;
                }
                long room = storage.roomFor(aspect, amount);
                if (room <= 0) {
                    return 0L;
                }
                int wanted = (int) Math.min(room, amount);
                int taken = transport.takeEssentia(resolved, wanted, side);
                if (taken <= 0) {
                    return 0L;
                }
                return storage.addById(aspect, taken);
            }
            // 推送：只推入在该面上接受内容的邻居。
            if (!transport.canInputFrom(side)) {

                return 0L;
            }
            long held = storage.amountOf(aspect);
            if (held <= 0) {
                return 0L;
            }
            int offered = (int) Math.min(held, amount);
            int accepted = transport.addEssentia(resolved, offered, side);

            if (accepted <= 0) {
                return 0L;
            }
            return storage.takeById(aspect, accepted);
        }
    }
}
