package net.fodoth.skina.goldenparadigm.impl.common.tool;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.config.GPClientConfig;
import net.fodoth.skina.goldenparadigm.config.GPServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 建筑手杖的放置规则：平面延伸目标与方块消耗。 */
public final class GPJizhiStaffPlacement {

    private static final int[][][] PLANE_NEIGHBOURS = {
            // 点击东/西面时的 YZ 平面：上下南北，再四角。
            {
                    {0, 1, 0}, {0, 0, -1}, {0, -1, 0}, {0, 0, 1},
                    {0, 1, -1}, {0, -1, -1}, {0, -1, 1}, {0, 1, 1}
            },
            // 点击上/下面时的 XZ 平面：东西南北，再四角。
            {
                    {1, 0, 0}, {0, 0, -1}, {-1, 0, 0}, {0, 0, 1},
                    {1, 0, -1}, {-1, 0, -1}, {-1, 0, 1}, {1, 0, 1}
            },
            // 点击南/北面时的 XY 平面：东上西下，再四角。
            {
                    {1, 0, 0}, {0, 1, 0}, {-1, 0, 0}, {0, -1, 0},
                    {1, 1, 0}, {-1, 1, 0}, {-1, -1, 0}, {1, -1, 0}
            }
    };

    private GPJizhiStaffPlacement() {
    }

    /** 实际生效的多格延伸上限：取客户端与服务端配置中的较小值。 */
    public static int extensionLimit() {
        return Math.min(GPClientConfig.jizhiStaffExtensionLimit(),
                GPServerConfig.jizhiStaffExtensionLimit());
    }

    public static boolean isFreePlacement(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (!GoldenParadigm.MODID.equals(id.getNamespace())) {
            return false;
        }
        return switch (id.getPath()) {
            case "airstone", "airstone_firm", "airstone_fragile",
                 "stepstone", "stepstone_firm", "stepstone_fragile" -> true;
            default -> false;
        };
    }

    public static int countInventoryItem(Player player, Item item) {
        Inventory inventory = player.getInventory();
        int count = 0;
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            ItemStack stack = inventory.getItem(index);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public static void consumeInventoryItem(Player player, Item item) {
        Inventory inventory = player.getInventory();
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            ItemStack stack = inventory.getItem(index);
            if (stack.is(item)) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    inventory.setItem(index, ItemStack.EMPTY);
                }
                return;
            }
        }
    }

    /**
     * 以点击的方块为起点，沿点击面所在平面向外延伸一层。
     *
     * <p>基准方块必须在与点击面平行的平面内相邻同种；每个新增格再沿点击面法线方向外移一格。
     * 扩展在平面内按八邻接逐层扩散，最多返回 {@code limit} 个可放置目标。</p>
     */
    public static List<BlockPos> extensionTargets(Level level, BlockPos clickedPos, Direction face,
                                                 BlockState clickedState, int limit) {
        int cap = Math.clamp(limit, 1, GPClientConfig.MAX_EXTENSION_LIMIT);
        List<BlockPos> targets = new ArrayList<>();
        BlockPos firstTarget = clickedPos.relative(face).immutable();
        if (!canPlaceAt(level, firstTarget)) {
            return targets;
        }

        Set<BlockPos> targetSet = new HashSet<>();
        Set<BlockPos> visitedSources = new HashSet<>();
        List<BlockPos> frontier = new ArrayList<>();
        BlockPos start = clickedPos.immutable();
        targets.add(firstTarget);
        targetSet.add(firstTarget);
        visitedSources.add(start);
        frontier.add(start);

        int head = 0;
        while (head < frontier.size() && targets.size() < cap) {
            BlockPos source = frontier.get(head++);
            for (int[] offset : planeOffsets(face)) {
                if (targets.size() >= cap) {
                    break;
                }
                BlockPos neighbourSource = source.offset(offset[0], offset[1], offset[2]);
                if (!visitedSources.add(neighbourSource)) {
                    continue;
                }
                if (!level.isLoaded(neighbourSource)
                        || !level.getBlockState(neighbourSource).is(clickedState.getBlock())) {
                    continue;
                }
                BlockPos target = neighbourSource.relative(face).immutable();
                if (!level.isLoaded(target) || !canPlaceAt(level, target)) {
                    continue;
                }
                if (!targetSet.add(target)) {
                    continue;
                }
                targets.add(target);
                frontier.add(neighbourSource);
            }
        }
        return targets;
    }

    private static boolean canPlaceAt(Level level, BlockPos target) {
        return level.getBlockState(target).isAir();
    }

    /**
     * 破坏模式的目标：单格只取点击方块；多格沿点击面所在平面扩散，取相连的同种方块。
     */
    public static List<BlockPos> breakTargets(Level level, BlockPos clickedPos, Direction face,
                                              boolean multi, int limit, ItemStack tool) {
        List<BlockPos> targets = new ArrayList<>();
        BlockState clickedState = level.getBlockState(clickedPos);
        if (!canBreak(level, clickedPos, clickedState, tool)) {
            return targets;
        }
        BlockPos start = clickedPos.immutable();
        targets.add(start);
        if (!multi) {
            return targets;
        }

        int cap = Math.clamp(limit, 1, GPClientConfig.MAX_EXTENSION_LIMIT);
        Set<BlockPos> visited = new HashSet<>();
        List<BlockPos> frontier = new ArrayList<>();
        visited.add(start);
        frontier.add(start);
        int head = 0;
        while (head < frontier.size() && targets.size() < cap) {
            BlockPos source = frontier.get(head++);
            for (int[] offset : planeOffsets(face)) {
                if (targets.size() >= cap) {
                    break;
                }
                BlockPos neighbour = source.offset(offset[0], offset[1], offset[2]);
                if (!visited.add(neighbour) || !level.isLoaded(neighbour)) {
                    continue;
                }
                BlockState state = level.getBlockState(neighbour);
                if (state.getBlock() != clickedState.getBlock()
                        || !canBreak(level, neighbour, state, tool)) {
                    continue;
                }
                targets.add(neighbour);
                frontier.add(neighbour);
            }
        }
        return targets;
    }

    private static boolean canBreak(Level level, BlockPos pos, BlockState state, ItemStack tool) {
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
            return false;
        }
        return !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
    }

    private static int[][] planeOffsets(Direction face) {
        return switch (face.getAxis()) {
            case X -> PLANE_NEIGHBOURS[0];
            case Y -> PLANE_NEIGHBOURS[1];
            case Z -> PLANE_NEIGHBOURS[2];
        };
    }
}
