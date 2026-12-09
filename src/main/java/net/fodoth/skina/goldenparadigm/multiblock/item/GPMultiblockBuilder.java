package net.fodoth.skina.goldenparadigm.multiblock.item;

import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockOrientation;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 按投影仪的朝向把结构里的机壳补进世界。
 *
 * <p>只补「机壳格」：端口格由玩家自己放，因为每个端口都有功能与朝向，
 * 替玩家猜一个只会做出跑不起来的机器。</p>
 */
public final class GPMultiblockBuilder {

    /** 端口标签；这面墙接受端口，但建造时不替玩家放。 */
    private static final TagKey<Block> PORTS =
            TagKey.create(Registries.BLOCK,
                    ResourceLocation.fromNamespaceAndPath("goldenparadigm", "multiblock/ports"));

    private GPMultiblockBuilder() {
    }

    public record Result(int placed, int missing) {
    }

    /**
     * 从玩家背包往结构里补机壳。
     *
     * @param layout   结构文件
     * @param forwards 结构的前方（与匹配使用同一套映射）
     * @param up       结构的上方
     */
    public static Result build(Level level, BlockPos masterPos, MultiblockPattern layout,
                               Direction forwards, Direction up, boolean mirrored, Player player) {
        if (level.isClientSide) {
            return new Result(0, 0);
        }
        boolean creative = player.getAbilities().instabuild;

        MultiblockPattern.Master master = layout.master();
        BlockPos anchor = MultiblockOrientation.frontTopLeft(masterPos, forwards, up, mirrored,
                master.column(), layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        int placed = 0;
        int missing = 0;
        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    if (layout.isWildcard(symbol) || !isCasing(layout, symbol)) {
                        continue;
                    }
                    BlockPos pos = MultiblockOrientation.cell(anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (pos.equals(masterPos)) {
                        continue;
                    }
                    if (!level.getBlockState(pos).canBeReplaced()) {
                        continue;
                    }
                    BlockState state = stateFor(layout, symbol, forwards.getOpposite(), mirrored);
                    if (state == null) {
                        continue;
                    }
                    if (!creative && !consume(player, state.getBlock())) {
                        missing++;
                        continue;
                    }
                    level.setBlock(pos, state, Block.UPDATE_ALL);
                    placed++;
                }
            }
        }
        if (!creative && placed > 0) {
            player.getInventory().setChanged();
        }
        return new Result(placed, missing);
    }

    /** 直接写 id 的格子是机壳；标签格只有不是端口标签时才是机壳。 */
    private static boolean isCasing(MultiblockPattern layout, char symbol) {
        String key = layout.keyAt(symbol);
        if (key == null) {
            return false;
        }
        if (!key.startsWith("#")) {
            return true;
        }
        TagKey<Block> tag = TagKey.create(Registries.BLOCK,
                ResourceLocation.parse(key.substring(1)));
        return !tag.equals(PORTS);
    }

    /** 一个符号代表哪个方块；标签取第一个不是端口的成员。 */
    @Nullable
    public static Block casingFor(MultiblockPattern layout, char symbol) {
        String key = layout.keyAt(symbol);
        if (key == null) {
            return null;
        }
        if (!key.startsWith("#")) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            return id == null ? null : BuiltInRegistries.BLOCK.get(id);
        }
        TagKey<Block> tag = TagKey.create(Registries.BLOCK,
                ResourceLocation.parse(key.substring(1)));
        var holders = BuiltInRegistries.BLOCK.getTag(tag);
        if (holders.isEmpty()) {
            return null;
        }
        for (var holder : holders.get()) {
            Block candidate = holder.value();
            if (!candidate.defaultBlockState().is(PORTS)) {
                return candidate;
            }
        }
        return null;
    }

    /** 格子最终的方块状态；结构文件里声明的状态按机器朝向旋转。 */
    @Nullable
    private static BlockState stateFor(MultiblockPattern layout, char symbol,
                                       Direction facing, boolean mirrored) {
        Block block = casingFor(layout, symbol);
        if (block == null) {
            return null;
        }
        BlockState state = block.defaultBlockState();
        String declared = layout.stateAt(symbol);
        if (declared != null) {
            state = applyDeclaredState(declared, block);
        }
        return reorient(state, facing, mirrored);
    }

    public static BlockState applyDeclaredState(@Nullable String declared, Block block) {
        BlockState state = block.defaultBlockState();
        if (declared == null) {
            return state;
        }
        String body = declared;
        int open = body.indexOf('[');
        if (open >= 0) {
            int close = body.lastIndexOf(']');
            body = close > open ? body.substring(open + 1, close) : body.substring(open + 1);
        }
        if (body.isBlank()) {
            return state;
        }
        for (String pair : body.split(",")) {
            int equals = pair.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String name = pair.substring(0, equals).trim();
            String value = pair.substring(equals + 1).trim();
            var property = block.getStateDefinition().getProperty(name);
            if (property != null) {
                state = setProperty(state, property, value);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState setProperty(
            BlockState state, net.minecraft.world.level.block.state.properties.Property<T> property,
            String text) {
        return property.getValue(text).map(value -> state.setValue(property, value)).orElse(state);
    }

    /** 只处理有水平朝向的状态；其余原样返回。 */
    private static BlockState reorient(BlockState state, Direction facing, boolean mirrored) {
        var property = state.getBlock().getStateDefinition().getProperty("facing");
        if (!(property instanceof
                DirectionProperty direction)) {
            return state;
        }
        Direction declared = state.getValue(direction);
        if (!declared.getAxis().isHorizontal()) {
            return state;
        }
        Direction target = rotate(declared, facing);
        if (mirrored) {
            target = target.getOpposite();
        }
        return state.setValue(direction, target);
    }

    /** 把「结构文件里的方向」映射到「机器自己的方向」。 */
    private static Direction rotate(Direction declared, Direction facing) {
        int steps = (facing.get2DDataValue() - Direction.NORTH.get2DDataValue() + 4) % 4;
        Direction result = declared;
        for (int i = 0; i < steps; i++) {
            result = result.getClockWise();
        }
        return result;
    }

    private static boolean consume(Player player, Block block) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() != block) {
                continue;
            }
            stack.shrink(1);
            return true;
        }
        return false;
    }
}
