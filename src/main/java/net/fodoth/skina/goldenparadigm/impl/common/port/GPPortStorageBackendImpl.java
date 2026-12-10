package net.fodoth.skina.goldenparadigm.impl.common.port;

import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.IBackend;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.UnaryOperator;

/**
 * {@link IBackend} 的实现：接上 Mekanism 的化学品与 Thaumcraft 的源质。
 *
 * <p>api 那一层的所有方法都只转发到这里，因此“这两个可选 mod 存在与否”的判断、以及点名它们类型的
 * 具体类，全部落在实现侧。本类被模组主类无条件实例化，所以本类自身的方法签名里不能出现任何 mod
 * 类型——真正的 mod 类型只写进两个嵌套的桥接类。</p>
 *
 * <p>嵌套类要等到首个调用它的方法执行时才会被解析，而那些方法只会在其内部的 mod 检查通过之后
 * （{@link #createChemical}、{@link #createEssentia}）或存储非空时才运行——存储非空本身就意味着
 * 对应的 mod 已经加载过。这正是未装这些 mod 的世界不会被牵连着加载它们的原因。</p>
 */
public final class GPPortStorageBackendImpl implements IBackend {

    private static final String MEKANISM = "mekanism";
    private static final String THAUMCRAFT = "thaumcraft";

    @Override
    @Nullable
    public Object createChemical(int tanks, long tankCapacity, BooleanSupplier singleCell,
                                 Runnable changedHook) {
        if (!ModList.get().isLoaded(MEKANISM)) {
            return null;
        }
        return MekanismBridge.create(tanks, tankCapacity, singleCell, changedHook);
    }

    @Override
    @Nullable
    public Object createEssentia(int tanks, int tankCapacity, BooleanSupplier singleCell,
                                 BooleanSupplier active, BooleanSupplier output,
                                 Runnable changedHook) {
        if (!ModList.get().isLoaded(THAUMCRAFT)) {
            return null;
        }
        return ThaumcraftBridge.create(tanks, tankCapacity, singleCell, active, output, changedHook);
    }

    @Override
    public void setChemicalQuota(Object storage, IntSupplier quota) {
        MekanismBridge.setQuota(storage, quota);
    }

    @Override
    public void setEssentiaQuota(Object storage, IntSupplier quota) {
        ThaumcraftBridge.setQuota(storage, quota);
    }

    @Override
    public void setChemicalRoom(Object storage, UnaryOperator<Long> room) {
        MekanismBridge.setRoom(storage, room);
    }

    @Override
    public void setEssentiaRoom(Object storage, IntUnaryOperator room) {
        ThaumcraftBridge.setRoom(storage, room);
    }

    @Override
    public CompoundTag saveChemical(Object storage, HolderLookup.Provider registries) {
        return MekanismBridge.save(storage, registries);
    }

    @Override
    public void loadChemical(Object storage, CompoundTag tag, HolderLookup.Provider registries) {
        MekanismBridge.load(storage, tag, registries);
    }

    @Override
    public List<GPRecipeStack> chemicalContents(Object storage) {
        return MekanismBridge.contents(storage);
    }

    @Override
    public CompoundTag saveEssentia(Object storage, HolderLookup.Provider registries) {
        return ThaumcraftBridge.save(storage, registries);
    }

    @Override
    public void loadEssentia(Object storage, CompoundTag tag, HolderLookup.Provider registries) {
        ThaumcraftBridge.load(storage, tag, registries);
    }

    @Override
    public List<GPRecipeStack> essentiaContents(Object storage) {
        return ThaumcraftBridge.contents(storage);
    }

    @Override
    public long essentiaAmount(Object storage, ResourceLocation aspect) {
        return ThaumcraftBridge.amount(storage, aspect);
    }

    @Override
    public long takeEssentia(Object storage, ResourceLocation aspect, long amount) {
        return ThaumcraftBridge.take(storage, aspect, amount);
    }

    @Override
    public long addEssentia(Object storage, ResourceLocation aspect, long amount) {
        return ThaumcraftBridge.add(storage, aspect, amount);
    }

    @Override
    public long essentiaRoom(Object storage, ResourceLocation aspect, long wanted) {
        return ThaumcraftBridge.room(storage, aspect, wanted);
    }

    @Override
    public List<ResourceLocation> essentiaAspects(Object storage) {
        return ThaumcraftBridge.aspects(storage);
    }

    @Override
    public long reachEssentia(@Nullable Object ours, ResourceLocation aspect, int amount,
                              Level level, BlockPos target, Direction side, boolean input) {
        return ThaumcraftBridge.reach(ours, aspect, amount, level, target, side, input);
    }

    @Override
    public List<ResourceLocation> neighbourEssentiaAspects(Level level, BlockPos target, Direction side) {
        return ThaumcraftBridge.neighbourAspects(level, target, side);
    }

    @Override
    public long chemicalAmount(Object storage, ResourceLocation chemical) {
        return MekanismBridge.amount(storage, chemical);
    }

    @Override
    public long takeChemical(Object storage, ResourceLocation chemical, long amount) {
        return MekanismBridge.take(storage, chemical, amount);
    }

    @Override
    public long addChemical(Object storage, ResourceLocation chemical, long amount) {
        return MekanismBridge.add(storage, chemical, amount);
    }

    @Override
    public long chemicalRoom(Object storage, ResourceLocation chemical, long wanted) {
        return MekanismBridge.room(storage, chemical, wanted);
    }

    @Override
    public List<ResourceLocation> chemicalIds(Object storage) {
        return MekanismBridge.ids(storage);
    }

    @Override
    public long reachChemical(@Nullable Object ours, ResourceLocation chemical, long amount,
                              Level level, BlockPos target, Direction side, boolean input) {
        return MekanismBridge.reach(ours, chemical, amount, level, target, side, input);
    }

    @Override
    public List<ResourceLocation> neighbourChemicalIds(Level level, BlockPos target, Direction side) {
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

        private static List<GPRecipeStack> contents(Object storage) {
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

        private static List<GPRecipeStack> contents(Object storage) {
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
