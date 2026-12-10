package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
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

/**
 * 可选 mod 存储的实际实现，由实现侧安装到 {@link GPPortStorages}。
 *
 * <p>方法签名只用中立类型（{@code Object}、{@link ResourceLocation}、{@link Level}、
 * {@link BlockPos}、{@link Direction}、{@link CompoundTag}、{@link HolderLookup.Provider}、
 * {@link GPRecipeStack} 以及供给器），因此这个接口本身可以在任何世界被链接。</p>
 *
 * <p>实现方负责在方法内部做 mod 是否存在的判断：返回 {@code null} 的 {@code create*} 表示这个
 * 种类在当前世界里不存在。</p>
 */
public interface IBackend {
    /**
     * 化学品 handler，mod 不在场时为 {@code null}。
     */
    @Nullable
    Object createChemical(int tanks, long tankCapacity, BooleanSupplier singleCell,
                          Runnable changedHook);

    /**
     * 源质容器，mod 不在场时为 {@code null}。
     */
    @Nullable
    Object createEssentia(int tanks, int tankCapacity, BooleanSupplier singleCell,
                          BooleanSupplier active, BooleanSupplier output,
                          Runnable changedHook);

    void setChemicalQuota(Object storage, IntSupplier quota);

    void setEssentiaQuota(Object storage, IntSupplier quota);

    void setChemicalRoom(Object storage, UnaryOperator<Long> room);

    void setEssentiaRoom(Object storage, IntUnaryOperator room);

    CompoundTag saveChemical(Object storage, HolderLookup.Provider registries);

    void loadChemical(Object storage, CompoundTag tag, HolderLookup.Provider registries);

    List<GPRecipeStack> chemicalContents(Object storage);

    CompoundTag saveEssentia(Object storage, HolderLookup.Provider registries);

    void loadEssentia(Object storage, CompoundTag tag, HolderLookup.Provider registries);

    List<GPRecipeStack> essentiaContents(Object storage);

    long essentiaAmount(Object storage, ResourceLocation aspect);

    long takeEssentia(Object storage, ResourceLocation aspect, long amount);

    long addEssentia(Object storage, ResourceLocation aspect, long amount);

    long essentiaRoom(Object storage, ResourceLocation aspect, long wanted);

    List<ResourceLocation> essentiaAspects(Object storage);

    long reachEssentia(@Nullable Object ours, ResourceLocation aspect, int amount,
                       Level level, BlockPos target, Direction side, boolean input);

    List<ResourceLocation> neighbourEssentiaAspects(Level level, BlockPos target, Direction side);

    long chemicalAmount(Object storage, ResourceLocation chemical);

    long takeChemical(Object storage, ResourceLocation chemical, long amount);

    long addChemical(Object storage, ResourceLocation chemical, long amount);

    long chemicalRoom(Object storage, ResourceLocation chemical, long wanted);

    List<ResourceLocation> chemicalIds(Object storage);

    long reachChemical(@Nullable Object ours, ResourceLocation chemical, long amount,
                       Level level, BlockPos target, Direction side, boolean input);

    List<ResourceLocation> neighbourChemicalIds(Level level, BlockPos target, Direction side);
}
