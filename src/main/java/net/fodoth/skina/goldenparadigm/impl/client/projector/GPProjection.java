package net.fodoth.skina.goldenparadigm.impl.client.projector;

import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 本地玩家当前正在看的那个投影。
 *
 * <p>纯客户端状态：右键主机切换，里面只存主机位置与维度。形状每帧从主机方块状态重读，
 * 所以左键重新定向或镜像主机后，投影会自己跟着变，不需要在这里记什么。</p>
 *
 * <p>打开投影时如果手持的投影仪带有拷贝数据，这里会保留一份快照；之后切出快捷栏也不会
 * 回落到按投影仪数量取等级。只有重新打开投影或显式清除拷贝数据时才会丢掉它。</p>
 */
public final class GPProjection {

    @Nullable
    private static BlockPos hostPos;

    @Nullable
    private static ResourceKey<Level> dimension;

    private static long expiresAt;

    /** 打开投影时手里的投影仪数量；切换物品后保留，避免投影自己降到一级。 */
    private static int projectorCount = 1;

    /** 打开投影时投影仪上的拷贝数据；切换快捷栏后保留。 */
    @Nullable
    private static GPProjectorItem.CopiedStructure copied;

    private GPProjection() {
    }

    public static void toggle(BlockPos pos, int projectors,
                              @Nullable GPProjectorItem.CopiedStructure copied) {
        if (pos.equals(hostPos)) {
            clear();
        } else {
            show(pos, projectors, copied);
        }
    }

    /** 打开投影，不关闭；补建之后用它把没放上的格子重新显示出来。 */
    public static void show(BlockPos pos, int projectors,
                            @Nullable GPProjectorItem.CopiedStructure copied) {
        hostPos = pos.immutable();
        projectorCount = Math.max(1, projectors);
        GPProjection.copied = copied;
        var level = Minecraft.getInstance().level;
        dimension = level == null ? null : level.dimension();
        long lifetime = GPMultiblockConfig.projectionDurationMs();
        expiresAt = lifetime > 0L ? System.currentTimeMillis() + lifetime : Long.MAX_VALUE;
    }

    /** 手里重新拿着投影仪时，用当前数量覆盖；空手或拿别的物品时保持原值。 */
    public static void setProjectorCount(int projectors) {
        if (projectors > 0) {
            projectorCount = projectors;
        }
    }

    public static int projectorCount() {
        return projectorCount;
    }

    /** 手里拿着带拷贝数据的投影仪时更新快照；拿别的物品时保留旧快照。 */
    public static void setCopied(@Nullable GPProjectorItem.CopiedStructure copied) {
        GPProjection.copied = copied;
    }

    public static void clearCopied() {
        copied = null;
    }

    @Nullable
    public static GPProjectorItem.CopiedStructure copied() {
        return copied;
    }

    public static void tick() {
        if (hostPos != null && System.currentTimeMillis() >= expiresAt) {
            clear();
        }
    }

    public static void clear() {
        hostPos = null;
        dimension = null;
        expiresAt = 0L;
        projectorCount = 1;
        copied = null;
    }

    @Nullable
    public static BlockPos hostPos() {
        return hostPos;
    }

    @Nullable
    public static ResourceKey<Level> dimension() {
        return dimension;
    }
}
