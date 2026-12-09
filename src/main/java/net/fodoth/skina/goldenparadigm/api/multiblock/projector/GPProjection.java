package net.fodoth.skina.goldenparadigm.api.multiblock.projector;

import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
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
 */
public final class GPProjection {

    @Nullable
    private static BlockPos hostPos;

    @Nullable
    private static ResourceKey<Level> dimension;

    private static long expiresAt;

    private GPProjection() {
    }

    public static void toggle(BlockPos pos) {
        if (pos.equals(hostPos)) {
            clear();
        } else {
            show(pos);
        }
    }

    /** 打开投影，不关闭；补建之后用它把没放上的格子重新显示出来。 */
    public static void show(BlockPos pos) {
        hostPos = pos.immutable();
        var level = Minecraft.getInstance().level;
        dimension = level == null ? null : level.dimension();
        long lifetime = GPMultiblockConfig.projectionDurationMs();
        expiresAt = lifetime > 0L ? System.currentTimeMillis() + lifetime : Long.MAX_VALUE;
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
