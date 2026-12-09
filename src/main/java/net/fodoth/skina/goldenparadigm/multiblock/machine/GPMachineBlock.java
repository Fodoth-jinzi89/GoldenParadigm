package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockHostBlock;
import org.jetbrains.annotations.NotNull;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockOrientation;

/**
 * 基础化学反应釜主机。
 *
 * <p>方块只承担朝向、成型状态与开窗；结构扫描、端口绑定与配方执行都在
 * {@link GPMachineBlockEntity} 里。朝向沿用六向 {@code facing} 加一个绕正面法线的
 * {@code roll}，与结构匹配使用同一套约定。</p>
 */
public class GPMachineBlock extends MultiblockHostBlock
        implements CTConnectedBlock {

    public static final DirectionProperty FACING = MultiblockHostBlock.FACING;

    public static final BooleanProperty MIRRORED = MultiblockHostBlock.MIRRORED;

    public static final BooleanProperty RUNNING = MultiblockHostBlock.RUNNING;

    public static final BooleanProperty CRAFTING = MultiblockHostBlock.CRAFTING;

    public static final IntegerProperty ROLL = MultiblockHostBlock.ROLL;

    public static final BooleanProperty FORMED = MultiblockHostBlock.FORMED;

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> WRENCH =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    /**
     * The structure this machine assembles, relative to {@code data/<namespace>/multiblock}.
     *
     * <p>Carried by the block rather than looked up from a table of block ids to structure ids:
     * the tile already answers {@link GPMachineBlockEntity#getMachineId()}, and a
     * second table would be one more thing to keep in step. The projector, the rotate helper and
     * the build pass all read this one field, so a second machine costs a constructor argument and
     * nothing else.</p>
     */
    private final String structurePath;

    /**
     * Builds the block entity for a placed host.
     *
     * <p>Carried by the block for the same reason as {@link #structurePath}: an entity type has to
     * match the block it sits in, and both machines share this block class, so the difference has
     * to come from the registration rather than from a branch here. With the factory in hand this
     * class needs no knowledge of any particular machine.</p>
     */
    private final BiFunction<BlockPos, BlockState, GPMachineBlockEntity> tileFactory;

    /**
     * The casing this machine is built from and draws its base plate with.
     *
     * <p>Supplied at registration for the same reason as the structure and the tile factory: both
     * machines share this class, so anything that differs between them has to arrive as a constructor
     * argument. It is also what lets the base plate join the connected texture of the casing wall
     * around it.</p>
     */
    private final Supplier<? extends Block> casing;

    /**
     * @param structurePath the structure file name, e.g. {@code chemical_reactor}
     * @param tileFactory   constructs this machine's block entity
     * @param casing        the casing this machine is built from
     */
    public GPMachineBlock(Properties properties, String structurePath,
                                         BiFunction<BlockPos, BlockState,
                                                 GPMachineBlockEntity> tileFactory,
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

    /**
     * The casing this machine's base plate draws.
     *
     * <p>Its front is an overlay on a casing plate, so the plate connects with the wall around it. The
     * casing comes from the registration, which is what keeps this class free of any particular
     * machine.</p>
     */
    @Override
    public Block casing(BlockState state) {
        return this.casing.get();
    }

    /**
     * Resolves the structure file this host projects and builds.
     *
     * <p>Returns {@code null} when the namespace-qualified id cannot be formed, which only happens
     * for a path that is not a valid resource location.</p>
     */
    @Nullable
    public ResourceLocation structureId() {
        return ResourceLocation.tryBuild(GoldenParadigm.MODID, this.structurePath);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MIRRORED, RUNNING, CRAFTING, ROLL, FORMED);
    }

    /**
     * Places the front against the face the player is looking at, all six directions included.
     *
     * <p>Deliberately does not fall back to a horizontal direction when the clicked face is the
     * top or bottom: the blockstate and its models cover {@code up} and {@code down}, and the
     * structure matcher probes every orientation, so the kettle has to be placeable facing up or
     * down rather than silently snapping level.</p>
     */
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
     * Roll the machine starts with.
     *
     * <p>A horizontal facing already encodes the direction it looks at, so it starts unrolled. Up
     * and down do not: the front face can spin on the spot, and which of those four spins feels
     * "not rotated" depends on where the player stands. The roll is therefore chosen so the face's
     * top edge points away from the player, giving them an upright screen.</p>
     */
    public static int initialRoll(BlockPlaceContext context, Direction facing) {
        if (!facing.getAxis().isVertical()) {
            return 0;
        }
        Direction playerFacing = context.getHorizontalDirection();
        // The player looks down at the face, so "upright" means the face's top edge points away
        // from them, along their own view direction. Pick the roll that puts the top there.
        for (int roll = 0; roll < MultiblockOrientation.QUARTER_TURNS; roll++) {
            if (MultiblockOrientation.up(facing, roll) == playerFacing) {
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
            // A vertical axis takes the roll with it, because the rotation spun the face in place.
            roll = Math.floorMod(roll + rollOf(rotation), MultiblockOrientation.QUARTER_TURNS);
        }
        return state.setValue(FACING, facing).setValue(ROLL, roll);
    }

    /** Quarter turns a structural rotation adds around a vertical facing. */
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
        // A reflection reverses handedness, so the front overlay is left-to-right swapped
        // whether the front stays on the same side or moves to the opposite one.
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(MIRRORED, !state.getValue(MIRRORED))
                .setValue(ROLL, Math.floorMod(-state.getValue(ROLL),
                        MultiblockOrientation.QUARTER_TURNS));
    }

    /**
     * Cycles the roll in place, which is how the wrench turns a vertical machine.
     *
     * @return the new state, with the next quarter turn applied
     */
    public BlockState cycledRoll(BlockState state) {
        int roll = state.getValue(ROLL);
        return state.setValue(ROLL, (roll + 1) % MultiblockOrientation.QUARTER_TURNS);
    }

    /**
     * 放置时什么也不做：成型完全由方块实体扫描决定，
     * 所以方块放下后先显示未成型外观，扫描通过后才切到成型贴图。
     */
    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState oldState,
                        boolean movedByPiston) {
    }

    /**
     * The entity for this block, built by the factory this machine was registered with.
     *
     * <p>An entity's registered type must match the block it sits in, and vanilla throws on
     * construction when it does not — so the factory has to be the one belonging to this machine,
     * which is why it comes from the registration.</p>
     */
    @Override
    protected GPMachineBlockEntity machineTile(@NotNull BlockPos pos, @NotNull BlockState state) {
        return this.tileFactory.apply(pos, state);
    }

    /**
     * Spins the front face a quarter turn when the machine is wrenched while sneaking.
     *
     * <p>竖立的主机没有放置线索告诉它正面该朝哪转，扳手是唯一能设定 roll 的手段。
     * 只限潜行右键，因为普通右键要开界面。</p>
     */
    @Override
    public @NotNull ItemInteractionResult useItemOn(@NotNull ItemStack stack, @NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos,
                                                    Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hitResult) {
        if (player.isShiftKeyDown() && stack.is(WRENCH)) {
            if (!level.isClientSide) {
                BlockState rolled = cycledRoll(state);
                level.setBlock(pos, rolled, Block.UPDATE_ALL);
                // roll 会改变“正确形状”的朝向，周期扫描看不出来，所以这里立刻重匹配一次。
                if (level.getBlockEntity(pos) instanceof GPMachineBlockEntity tile) {
                    tile.reorient();
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    /**
     * 无论是否成型都打开主机界面。
     *
     * <p>主机有自己的屏幕，状态行已经说明成型与否，所以不需要额外聊天提示，
     * 只要把位置写进开窗包，让菜单工厂读回来。</p>
     */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, Level level, @NotNull BlockPos pos,
                                                        @NotNull Player player, @NotNull BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof GPMachineBlockEntity tile) {
            serverPlayer.openMenu(tile, buffer -> buffer.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    /**
     * Remember the anvil name that was on the placed item, so the GUI title can show it.
     */
    @Override
    public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, LivingEntity placer, @NotNull ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && stack.has(DataComponents.CUSTOM_NAME)
                && level.getBlockEntity(pos) instanceof GPMachineBlockEntity tile) {
            tile.setCustomName(stack.getHoverName());
        }
    }

    /**
     * Returns the controller slot exactly the way the vanilla bird nest does it.
     *
     * <p>{@code Containers.dropContentsOnDestroy} is the only variant that is correct here: it
     * guards on the block actually changing — so replacing the kettle with itself, or a state
     * update, drops nothing — and it reads the tile's container view, which for us is the single
     * controller slot. Dropping the stack by hand would either miss that guard or double up with
     * 原实现的 own {@code drops()} call.</p>
     */
    @Override
    public void onRemove(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState newState,
                         boolean movedByPiston) {
        // Unfreeze the ports before this tile stops existing. Breaking the controller is the one
        // teardown that does not go through the machine's own dismantle path, so without this the
        // ports would keep the channel lock a running craft put on them.
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof GPMachineBlockEntity machine) {
            machine.onBlockRemoved();
        }
        Containers.dropContentsOnDestroy(state, newState, level, pos);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
