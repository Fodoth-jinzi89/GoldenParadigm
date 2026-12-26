package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;

/**
 * 按投影仪的朝向把结构里的机壳补进世界。
 *
 * <p>只补「机壳格」：端口格由玩家自己放，因为每个端口都有功能与朝向，
 * 替玩家猜一个只会做出跑不起来的机器。</p>
 */
public final class GPStructureBuilder {

    /** 端口标签；这面墙接受端口，但建造时不替玩家放。 */
    private static final TagKey<Block> PORTS =
            TagKey.create(Registries.BLOCK,
                    ResourceLocation.fromNamespaceAndPath("goldenparadigm", "multiblock/ports"));

    private GPStructureBuilder() {
    }

    /**
     * 从玩家背包往结构里补机壳。
     *
     * @param layout   结构文件
     * @param forwards 结构的前方（与匹配使用同一套映射）
     * @param up       结构的上方
     */
    public static GPStructureBuildResult build(Level level, BlockPos masterPos, GPStructurePattern layout,
                                               Direction forwards, Direction up, boolean mirrored, Player player) {
        return build(level, masterPos, layout, forwards, up, mirrored, player, Set.of(), Map.of());
    }

    /**
     * 同 {@link #build(Level, BlockPos, GPStructurePattern, Direction, Direction, boolean, Player)}，
     * 但允许覆盖 {@code upgradeCells} 中的格子。
     *
     * <p>一级升二级时，旧形状的某些格子与二级的目标方块不同（一级的机壳格可能要放线圈），
     * 而普通建造会跳过所有不可替换的格子。升级集合里的格子可以原地替换：方块种类相同只改状态、
     * 不消耗材料；种类不同才消耗新材料并掉出旧方块。集合外的已有方块仍保持“不碰”。</p>
     */
    public static GPStructureBuildResult build(Level level, BlockPos masterPos, GPStructurePattern layout,
                                               Direction forwards, Direction up, boolean mirrored,
                                               Player player, Set<BlockPos> upgradeCells) {
        return build(level, masterPos, layout, forwards, up, mirrored, player, upgradeCells, Map.of());
    }

    /**
     * 同 {@link #build(Level, BlockPos, GPStructurePattern, Direction, Direction, boolean, Player, Set)}，
     * 但允许用结构页拷贝的 {@code edits} 覆盖指定格子的方块。
     *
     * <p>{@code edits} 的键是结构模型坐标 {@code (column, layer, row)}，值是要替换成的方块。
     * 被替换的格子即使原本是端口格也会参与建造，因为玩家已经明确指定了那一格。</p>
     */
    public static GPStructureBuildResult build(Level level, BlockPos masterPos, GPStructurePattern layout,
                                               Direction forwards, Direction up, boolean mirrored,
                                               Player player, Set<BlockPos> upgradeCells,
                                               Map<BlockPos, Block> edits) {
        if (level.isClientSide) {
            return new GPStructureBuildResult(0, 0);
        }
        boolean creative = player.getAbilities().instabuild;

        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(masterPos, forwards, up, mirrored,
                master.column(), layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        int placed = 0;
        int missing = 0;
        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    if (layout.isWildcard(symbol)) {
                        continue;
                    }
                    BlockPos modelPos = new BlockPos(column, layer, row);
                    Block edit = edits.get(modelPos);
                    if (edit == null && !isCasing(layout, symbol)) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (pos.equals(masterPos)) {
                        continue;
                    }
                    BlockState existing = level.getBlockState(pos);
                    boolean occupied = !existing.canBeReplaced();
                    boolean upgrade = occupied && upgradeCells.contains(pos);
                    if (occupied && !upgrade) {
                        continue;
                    }
                    BlockState state = edit != null
                            ? stateFor(layout, symbol, edit, forwards.getOpposite(), mirrored)
                            : stateFor(layout, symbol, forwards.getOpposite(), mirrored);
                    if (state == null) {
                        continue;
                    }
                    if (upgrade && existing.getBlock() == state.getBlock()) {
                        // 同种方块只更新状态：升级不该为一格已经存在的机壳再收一次材料。
                        if (!existing.equals(state)) {
                            level.setBlock(pos, state, Block.UPDATE_ALL);
                            placed++;
                        }
                        continue;
                    }
                    if (!creative && !consume(player, state.getBlock())) {
                        missing++;
                        continue;
                    }
                    if (upgrade && !existing.isAir()) {
                        // 旧形状的方块被换掉了；掉出来让玩家回收，而不是凭空消失。
                        Block.popResource(level, pos, new ItemStack(existing.getBlock()));
                    }
                    level.setBlock(pos, state, Block.UPDATE_ALL);
                    placed++;
                }
            }
        }
        if (!creative && placed > 0) {
            player.getInventory().setChanged();
        }
        return new GPStructureBuildResult(placed, missing);
    }

    /** 直接写 id 的格子是机壳；标签格只有不是端口标签时才是机壳。 */
    private static boolean isCasing(GPStructurePattern layout, char symbol) {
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
    public static Block casingFor(GPStructurePattern layout, char symbol) {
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
    public static BlockState stateFor(GPStructurePattern layout, char symbol,
                                      Direction facing, boolean mirrored) {
        Block block = casingFor(layout, symbol);
        return block == null ? null : stateFor(layout, symbol, block, facing, mirrored);
    }

    /** 指定替换方块时该格子的最终状态；声明状态仍按符号取，再按机器朝向旋转。 */
    @Nullable
    public static BlockState stateFor(GPStructurePattern layout, char symbol, Block block,
                                      Direction facing, boolean mirrored) {
        if (block == null) {
            return null;
        }
        BlockState state = block.defaultBlockState();
        String declared = layout.stateAt(symbol);
        if (declared != null) {
            state = applyDeclaredState(declared, block);
        }
        return layout.nbtDirect()
                ? reorientDirect(state, facing, mirrored)
                : reorient(state, facing, mirrored);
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

    /** 只处理方向属性；其余原样返回。 */
    private static BlockState reorient(BlockState state, Direction facing, boolean mirrored) {
        // 世界建造与投影必须和预览共用同一套方向映射：facing / horizontal_facing / axis
        // 以及栏杆的四向连接位都要转，不能只转 facing。
        return reorientPreview(state, facing, mirrored);
    }

    /**
     * 把结构文件里声明的方向映射到预览的默认朝向。
     *
     * <p>预览按 {@code (column, layer, row)} 直接摆放，等同于整机
     * {@code facing = SOUTH, mirrored = false}；而结构文件里的 {@code facing} 是在机器自己的
     * 坐标系里写的。这里按与建造器相同的映射把它转过来，否则每台机器的朝向都会被读成世界方向：
     * 南变成北、东西不变，转角螺栓会全部朝内。</p>
     *
     * <p>预览与世界建造、投影共用这一套映射；预览只是把机器朝向固定为
     * {@code facing = SOUTH, mirrored = false}。</p>
     */
    public static BlockState reorientForPreview(BlockState state) {
        return reorientPreview(state, Direction.SOUTH, false);
    }

    /** NBT 直出结构以主机朝北写成；预览把整机绕 Y 轴转 180°，让机器正面朝向镜头。 */
    public static BlockState reorientForPreview(BlockState state, GPStructurePattern layout) {
        if (layout != null && layout.nbtDirect()) {
            return reorientDirect(state, Direction.SOUTH, false);
        }
        return reorientForPreview(state);
    }

    /**
     * NBT 直出结构的状态映射：只做绕 Y 轴的纯旋转，不做任何镜像。
     *
     * <p>先让方块自己 {@link BlockState#rotate}：楼梯与雕花地毯共用 {@code StairsShape}，
     * 但前者 180° 时要交换左右、后者只改 {@code facing}，只有方块自己的实现知道该怎么做。
     * 随后再按属性名覆盖方向类字段，覆盖模组自定义的 {@code facing}、`axis` 与四面连接位。</p>
     */
    private static BlockState reorientDirect(BlockState state, Direction facing, boolean mirrored) {
        int steps = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        BlockState result = state.rotate(rotationFor(steps));
        result = rotateDirection(result, state, "facing", direction -> rotateY(direction, steps));
        result = rotateDirection(result, state, "horizontal_facing",
                direction -> rotateY(direction, steps));
        result = rotateAxis(result, state, steps);
        return rotateConnectionProperties(result, state, direction -> rotateY(direction, steps));
    }

    private static Rotation rotationFor(int steps) {
        return switch (steps % 4) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalStateException("steps=" + steps);
        };
    }

    private static Direction rotateY(Direction direction, int steps) {
        if (direction.getAxis() == Direction.Axis.Y) {
            return direction;
        }
        Direction result = direction;
        for (int step = 0; step < steps % 4; step++) {
            result = result.getClockWise();
        }
        return result;
    }

    /** 按属性名旋转一个方向属性，模组自建的 facing 也能覆盖到。 */
    private static BlockState rotateDirection(BlockState result, BlockState original, String name,
                                              java.util.function.Function<Direction, Direction> mapping) {
        if (original.getBlock().getStateDefinition().getProperty(name)
                instanceof DirectionProperty property) {
            return result.setValue(property, mapping.apply(original.getValue(property)));
        }
        return result;
    }

    /** 按属性名旋转 {@code axis}；只交换水平轴，Y 不变。 */
    private static BlockState rotateAxis(BlockState result, BlockState original, int steps) {
        Property<?> property = original.getBlock().getStateDefinition().getProperty("axis");
        if (property == null || !original.hasProperty(property)) {
            return result;
        }
        String name = propertyName(original, property);
        if (name == null) {
            return result;
        }
        String rotated = switch (name) {
            case "x" -> switch (steps % 2) {
                case 0 -> "x";
                default -> "z";
            };
            case "z" -> switch (steps % 2) {
                case 0 -> "z";
                default -> "x";
            };
            default -> name;
        };
        if (rotated.equals(name)) {
            return result;
        }
        return property.getValue(rotated)
                .map(value -> setProperty(result, property, value))
                .orElse(result);
    }

    /** 把四个水平连接位整体搬到旋转后的方向；值类型不限（布尔、WallSide 等）。 */
    private static BlockState rotateConnectionProperties(BlockState result, BlockState original,
                                                         java.util.function.Function<Direction, Direction> mapping) {
        Direction[] directions = {
                Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
        };
        Property<?>[] properties = new Property<?>[directions.length];
        Object[] values = new Object[directions.length];
        for (int i = 0; i < directions.length; i++) {
            Property<?> property = original.getBlock().getStateDefinition()
                    .getProperty(directions[i].getName());
            if (property == null || !original.hasProperty(property)) {
                return result;
            }
            properties[i] = property;
            values[i] = original.getValue(property);
        }
        for (int i = 0; i < directions.length; i++) {
            Direction target = mapping.apply(directions[i]);
            result = setProperty(result, properties[indexOf(target)], values[i]);
        }
        return result;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String propertyName(BlockState state, Property<?> property) {
        Property raw = property;
        return raw.getName(state.getValue(raw));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState setProperty(BlockState state, Property<?> property, Object value) {
        return state.setValue((Property) property, (Comparable) value);
    }

    /**
     * 把状态里的方向属性从结构文件坐标系搬到机器坐标系。
     *
     * <p>三种属性会被重映射：{@code facing}、{@code horizontal_facing} 与 {@code axis}；
     * 扳手/楼梯的 {@code half}、{@code waterlogged} 保持原样。楼梯/雕花地毯的 {@code shape}
     * 是相对于 facing 的左右形状，结构文件到机器的映射若含镜像，必须一并翻转；否则实方块
     * 靠邻居更新会自己修正，而投影不会，就会看到地毯连接方向错误。</p>
     */
    private static BlockState reorientPreview(BlockState state, Direction facing, boolean mirrored) {
        BlockState result = state;
        ShapeTransform shapeTransform = shapeTransform(facing, mirrored);
        if (shapeTransform != null) {
            BlockState transformed = state.mirror(shapeTransform.mirror())
                    .rotate(shapeTransform.rotation());
            result = copyShape(result, transformed);
        }
        // 按属性名查找，而不是只认 BlockStateProperties 的静态实例：模组自建的 facing
        // 属性（铜十字螺栓就是）名字相同但不是同一个对象，用静态实例会漏掉。
        if (result.getBlock().getStateDefinition().getProperty("facing")
                instanceof DirectionProperty direction) {
            result = result.setValue(direction,
                    toWorld(result.getValue(direction), facing, mirrored));
        }
        if (result.getBlock().getStateDefinition().getProperty("horizontal_facing")
                instanceof DirectionProperty horizontal) {
            result = result.setValue(horizontal,
                    toWorld(result.getValue(horizontal), facing, mirrored));
        }
        if (result.hasProperty(BlockStateProperties.AXIS)) {
            Direction.Axis authored = result.getValue(BlockStateProperties.AXIS);
            Direction oneEnd = authored == Direction.Axis.Y ? Direction.UP
                    : Direction.fromAxisAndDirection(authored, Direction.AxisDirection.POSITIVE);
            result = result.setValue(BlockStateProperties.AXIS,
                    toWorld(oneEnd, facing, mirrored).getAxis());
        }
        return rotateConnectionProperties(result, state,
                direction -> toWorld(direction, facing, mirrored));
    }

    /**
     * 结构文件到机器的方向映射对应的镜像/旋转组合；只有旋转时返回 {@link Rotation#NONE}。
     *
     * <p>用结构文件自己的轴（东、上、南）计算方向同构，再暴力匹配十六种
     * {@link Mirror} + {@link Rotation} 组合。楼梯/地毯的 shape 必须按完整同构变换，
     * 只翻转某一个轴在斜向镜像下不够。</p>
     */
    @Nullable
    private static ShapeTransform shapeTransform(Direction facing, boolean mirrored) {
        int index = facing.ordinal() * 2 + (mirrored ? 1 : 0);
        ShapeTransform cached = SHAPE_TRANSFORMS[index];
        if (cached != null) {
            return cached == NONE_TRANSFORM ? null : cached;
        }
        for (Rotation rotation : Rotation.values()) {
            for (Mirror mirror : Mirror.values()) {
                boolean matches = true;
                for (Direction direction : Direction.values()) {
                    if (rotation.rotate(mirror.mirror(direction))
                            != toWorld(direction, facing, mirrored)) {
                        matches = false;
                        break;
                    }
                }
                if (matches) {
                    ShapeTransform result = mirror == Mirror.NONE && rotation == Rotation.NONE
                            ? NONE_TRANSFORM : new ShapeTransform(mirror, rotation);
                    SHAPE_TRANSFORMS[index] = result;
                    return result == NONE_TRANSFORM ? null : result;
                }
            }
        }
        SHAPE_TRANSFORMS[index] = NONE_TRANSFORM;
        return null;
    }

    private record ShapeTransform(Mirror mirror, Rotation rotation) {
    }

    private static final ShapeTransform NONE_TRANSFORM =
            new ShapeTransform(Mirror.NONE, Rotation.NONE);

    private static final ShapeTransform[] SHAPE_TRANSFORMS = new ShapeTransform[12];

    /** 只把楼梯/地毯的 shape 从镜像后的状态抄回来，facing 仍走统一的 toWorld 映射。 */
    private static BlockState copyShape(BlockState target, BlockState source) {
        Property<?> shape = target.getBlock().getStateDefinition().getProperty("shape");
        if (shape == null || !source.hasProperty(shape)) {
            return target;
        }
        return copyProperty(target, source, shape);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copyProperty(BlockState target, BlockState source,
                                           Property<?> property) {
        return target.setValue((Property) property, (Comparable) source.getValue((Property) property));
    }

    /** NORTH / EAST / SOUTH / WEST 数组里的下标。 */
    private static int indexOf(Direction direction) {
        return switch (direction) {
            case NORTH -> 0;
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /**
     * 把结构文件里的方向映射到机器坐标系。
     *
     * <p>结构文件的行自北向南，所以文件的北是 {@code -forwards}、东是 {@code right}。二者都由
     * {@code forwards/up} 推出，镜像时再翻转 right，因此镜像机器也能正确。</p>
     */
    private static Direction toWorld(Direction authored, Direction facing, boolean mirrored) {
        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.baseUp(facing);
        Direction right = GPStructureOrientation.right(forwards, up);
        if (mirrored) {
            right = right.getOpposite();
        }
        return switch (authored) {
            case NORTH -> forwards.getOpposite();
            case SOUTH -> forwards;
            case EAST -> right;
            case WEST -> right.getOpposite();
            case UP -> up;
            case DOWN -> up.getOpposite();
        };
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
