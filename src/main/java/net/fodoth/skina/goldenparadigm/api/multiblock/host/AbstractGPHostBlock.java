package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import com.mojang.serialization.MapCodec;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * 多方块主机方块。
 *
 * <p>所有朝向、成型状态、放置/旋转/镜像、扳手操作与开窗都在这里，具体机器只需在注册时
 * 给出结构 id、方块实体工厂与机壳。{@code FACING} 覆盖六个方向，{@code ROLL} 表示正面
 * 绕自身法线的四分之一转。</p>
 */
public class AbstractGPHostBlock extends BaseEntityBlock implements ICTConnectedBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty MIRRORED = BooleanProperty.create("mirrored");
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");
    public static final BooleanProperty CRAFTING = BooleanProperty.create("crafting");
    public static final IntegerProperty ROLL = IntegerProperty.create("roll", 0, 3);
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    private static final TagKey<Item> WRENCH =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    /**
     * 本模组 id 的本地副本。
     *
     * <p>刻意不引用 {@code GoldenParadigm.MODID}：那是实现层的入口类，api 包一旦 import 它，
     * api 就再也无法脱离实现层编译或复用。值必须与 {@code neoforge.mods.toml} 里的 modid 一致。</p>
     */
    private static final String MODID = "goldenparadigm";

    /** 本机装配的结构，相对于 {@code data/<命名空间>/multiblock}。 */
    private final String structurePath;

    /** 方块实体工厂；实体类型必须与方块匹配，因此由注册时提供。 */
    private final BiFunction<BlockPos, BlockState, ? extends AbstractGPHostBE> tileFactory;

    /** 本机底板所用的机壳，同时决定它与周围机壳墙的连接纹理。 */
    private final Supplier<? extends Block> casing;

    public AbstractGPHostBlock(Properties properties, String structurePath,
                             BiFunction<BlockPos, BlockState, ? extends AbstractGPHostBE> tileFactory,
                             Supplier<? extends Block> casing) {
        super(properties);
        this.structurePath = structurePath;
        this.tileFactory = tileFactory;
        this.casing = casing;
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(MIRRORED, false)
                .setValue(RUNNING, false)
                .setValue(CRAFTING, false)
                .setValue(ROLL, 0)
                .setValue(FORMED, false));
    }

    @Override
    public Block casing(BlockState state) {
        return this.casing.get();
    }

    /** 主机投影与建造所用的结构文件；路径不是合法资源位置时为 {@code null}。 */
    @Nullable
    public ResourceLocation structureId() {
        return ResourceLocation.tryBuild(MODID, this.structurePath);
    }

    @Override
    protected @NotNull MapCodec<? extends BaseEntityBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MIRRORED, RUNNING, CRAFTING, ROLL, FORMED);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return this.tileFactory.apply(pos, state);
    }

    @Override
    protected @NotNull RenderShape getRenderShape(@NotNull BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            @NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof AbstractGPHostBE host) {
                host.serverTick(tickLevel);
            }
        };
    }

    /** 正面朝向玩家所看的方向，包含全部六个方向。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean mirrored = context.getPlayer() != null && context.getPlayer().isShiftKeyDown();
        Direction facing = context.getNearestLookingDirection().getOpposite();
        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(MIRRORED, mirrored)
                .setValue(ROLL, initialRoll(context, facing));
    }

    /**
     * 机器起始的 roll 值。
     *
     * <p>水平朝向本身已编码了方向；上下朝向则让正面的上边缘背对玩家。面朝下时正面从下方观看，
     * 上边缘朝向玩家才正立，因此目标方向取反。</p>
     */
    public static int initialRoll(BlockPlaceContext context, Direction facing) {
        if (!facing.getAxis().isVertical()) {
            return 0;
        }
        Direction playerFacing = context.getHorizontalDirection();
        Direction wanted = facing == Direction.DOWN ? playerFacing.getOpposite() : playerFacing;
        for (int roll = 0; roll < GPStructureOrientation.QUARTER_TURNS; roll++) {
            if (GPStructureOrientation.up(facing, roll) == wanted) {
                return roll;
            }
        }
        return 0;
    }

    @Override
    public @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        Direction facing = rotation.rotate(state.getValue(FACING));
        int roll = state.getValue(ROLL);
        if (state.getValue(FACING).getAxis().isVertical()) {
            roll = Math.floorMod(roll - rollOf(rotation) * facing.getStepY(),
                    GPStructureOrientation.QUARTER_TURNS);
        }
        return state.setValue(FACING, facing).setValue(ROLL, roll);
    }

    private static int rollOf(Rotation rotation) {
        return switch (rotation) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 2;
            case COUNTERCLOCKWISE_90 -> 3;
        };
    }

    @Override
    public @NotNull BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror) {
        if (mirror == Mirror.NONE) {
            return state;
        }
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(MIRRORED, !state.getValue(MIRRORED))
                .setValue(ROLL, Math.floorMod(-state.getValue(ROLL),
                        GPStructureOrientation.QUARTER_TURNS));
    }

    /** 原地循环 roll，这是扳手转动竖直机器的办法。 */
    public BlockState cycledRoll(BlockState state) {
        int roll = state.getValue(ROLL);
        return state.setValue(ROLL, (roll + 1) % GPStructureOrientation.QUARTER_TURNS);
    }

    /** 放置时什么也不做：成型完全由方块实体扫描决定。 */
    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos,
                        @NotNull BlockState oldState, boolean movedByPiston) {
    }

    /** 潜行时用扳手右击，让正面转四分之一圈。 */
    @Override
    public @NotNull ItemInteractionResult useItemOn(@NotNull ItemStack stack, @NotNull BlockState state,
                                                    @NotNull Level level, @NotNull BlockPos pos,
                                                    Player player, @NotNull InteractionHand hand,
                                                    @NotNull BlockHitResult hitResult) {
        if (player.isShiftKeyDown() && stack.is(WRENCH)) {
            if (!level.isClientSide) {
                BlockState rolled = cycledRoll(state);
                level.setBlock(pos, rolled, Block.UPDATE_ALL);
                if (level.getBlockEntity(pos) instanceof AbstractGPHostBE host) {
                    host.reorient();
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    /** 无论是否成型都打开主机界面。 */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, Level level,
                                                        @NotNull BlockPos pos, @NotNull Player player,
                                                        @NotNull BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof AbstractGPHostBE host) {
            serverPlayer.openMenu(host, buffer -> buffer.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    /** 记住放置物品上的铁砧名，使界面标题能够显示它。 */
    @Override
    public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state,
                            LivingEntity placer, @NotNull ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AbstractGPHostBE host) {
            if (placer instanceof Player player) {
                host.setPlacerUuid(player.getUUID());
            }
            if (stack.has(DataComponents.CUSTOM_NAME)) {
                host.setCustomName(stack.getHoverName());
            }
        }
    }

    /** 解冻端口、归还控制器槽，再交给基类做最终清理。 */
    @Override
    public void onRemove(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos,
                         @NotNull BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof AbstractGPHostBE host) {
            host.onBlockRemoved();
        }
        Containers.dropContentsOnDestroy(state, newState, level, pos);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
