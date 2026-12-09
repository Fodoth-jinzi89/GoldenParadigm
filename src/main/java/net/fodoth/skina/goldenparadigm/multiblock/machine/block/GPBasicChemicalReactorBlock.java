package net.fodoth.skina.goldenparadigm.multiblock.machine.block;

import net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPBasicChemicalReactorBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.Nullable;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockOrientation;

/**
 * 基础化学反应釜主机。
 *
 * <p>方块只承担朝向、成型状态与开窗；结构扫描、端口绑定与配方执行都在
 * {@link GPBasicChemicalReactorBE} 里。朝向沿用六向 {@code facing} 加一个绕正面法线的
 * {@code roll}，与结构匹配使用同一套约定。</p>
 */
public class GPBasicChemicalReactorBlock extends MultiblockHostBlock
        implements CTConnectedBlock {

    public static final DirectionProperty FACING = MultiblockHostBlock.FACING;

    public static final BooleanProperty MIRRORED = MultiblockHostBlock.MIRRORED;

    public static final BooleanProperty RUNNING = MultiblockHostBlock.RUNNING;

    public static final BooleanProperty CRAFTING = MultiblockHostBlock.CRAFTING;

    public static final IntegerProperty ROLL = MultiblockHostBlock.ROLL;

    public static final BooleanProperty FORMED = MultiblockHostBlock.FORMED;

    private static final TagKey<Item> WRENCH =
            TagKey.create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    /**
     * 本机装配的结构，相对于 {@code data/<命名空间>/multiblock}。
     *
     * <p>放在方块上而不是从"方块 id 到结构 id"的表中查：方块实体已经回答
     * {@link GPBasicChemicalReactorBE#getMachineId()}，再加一张表就多了一处要同步的东西。
     * 投影器、旋转辅助方法与建造流程都读这一个字段，因此增加第二种机器只需一个构造参数，
     * 别无其他。</p>
     */
    private final String structurePath;

    /**
     * 为放置下的主机创建方块实体。
     *
     * <p>由方块携带，理由同 {@link #structurePath}：实体类型必须与它所在的方块匹配，
     * 而两种机器共用本方块类，因此差异必须来自注册而不是这里的某个分支。
     * 拿到工厂之后，本类就不需要知道任何具体机器。</p>
     */
    private final BiFunction<BlockPos, BlockState, GPBasicChemicalReactorBE> tileFactory;

    /**
     * 本机所用的机壳，也是其底板的贴图来源。
     *
     * <p>在注册时提供，理由同结构与方块实体工厂：两种机器共用本类，
     * 因此它们之间的任何差异都必须以构造参数形式传入。它也是让底板能与周围机壳墙的
     * 连接纹理相连的原因。</p>
     */
    private final Supplier<? extends Block> casing;

    /**
     * @param structurePath 结构文件名，例如 {@code chemical_reactor}
     * @param tileFactory   创建本机的方块实体
     * @param casing        本机所用的机壳
     */
    public GPBasicChemicalReactorBlock(Properties properties, String structurePath,
                                       BiFunction<BlockPos, BlockState,
                                               GPBasicChemicalReactorBE> tileFactory,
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
     * 本机底板绘制的机壳。
     *
     * <p>它的正面是覆盖在机壳板上的叠加层，因此该板能与周围的墙相连。
     * 机壳来自注册，这正是让本类不含任何具体机器知识的原因。</p>
     */
    @Override
    public Block casing(BlockState state) {
        return this.casing.get();
    }

    /**
     * 解析主机投影与建造所用的结构文件。
     *
     * <p>无法构成带命名空间的 id 时返回 {@code null}，这只会发生在路径不是合法资源位置的情况。</p>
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
     * 让正面朝向玩家所看的方向，包含全部六个方向。
     *
     * <p>点击面为顶或底时有意不回退到水平方向：方块状态及其模型覆盖 {@code up} 与 {@code down}，
     * 而结构匹配器会检试每个朝向，因此反应釜必须能朝上或朝下放置，
     * 而不是悄悄被掰平。</p>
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
     * 机器起始的 roll 值。
     *
     * <p>水平朝向本身已编码了它看向的方向，因此起始不旋转。上下朝向则不然：
     * 正面可以原地打转，而这四种转法中哪一种感觉"没转过"取决于玩家站在哪里。
     * 因此 roll 的选择是让正面的上边缘背对玩家，给他们一个正的界面。</p>
     */
    public static int initialRoll(BlockPlaceContext context, Direction facing) {
        if (!facing.getAxis().isVertical()) {
            return 0;
        }
        Direction playerFacing = context.getHorizontalDirection();
        // 玩家俯视该面，因此"正立"意味着面的上边缘背对他们，
        // 沿着他们自己的视线方向。挑一个把上边缘放在那里的 roll。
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
            // 垂直轴会带着 roll 一起走，因为旋转让该面原地转了一圈。
            roll = Math.floorMod(roll + rollOf(rotation), MultiblockOrientation.QUARTER_TURNS);
        }
        return state.setValue(FACING, facing).setValue(ROLL, roll);
    }

    /** 结构旋转在垂直朝向上额外增加的圈数（四分之一圈为单位）。 */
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
        // 反射会反转手性，因此无论正面留在同侧还是移到对面，
        // 正面叠加层都要左右交换。
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(MIRRORED, !state.getValue(MIRRORED))
                .setValue(ROLL, Math.floorMod(-state.getValue(ROLL),
                        MultiblockOrientation.QUARTER_TURNS));
    }

    /**
     * 原地循环 roll，这是扳手转动竖直机器的办法。
     *
     * @return 应用了下一四分之一圈后的新状态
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
     * 本方块的方块实体，由本机注册时所用的工厂创建。
     *
     * <p>实体注册的类型必须与它所在的方块匹配，不匹配时原版会在构造时抛异常——
     * 因此工厂必须属于当前这台机器，这也是它来自注册的原因。</p>
     */
    @Override
    protected GPBasicChemicalReactorBE machineTile(@NotNull BlockPos pos, @NotNull BlockState state) {
        return this.tileFactory.apply(pos, state);
    }

    /**
     * 潜行时用扳手右击，让正面转四分之一圈。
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
                if (level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE tile) {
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
                && level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE tile) {
            serverPlayer.openMenu(tile, buffer -> buffer.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    /**
     * 记住放置物品上的铁砧名，使界面标题能够显示它。
     */
    @Override
    public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, LivingEntity placer, @NotNull ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && stack.has(DataComponents.CUSTOM_NAME)
                && level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE tile) {
            tile.setCustomName(stack.getHoverName());
        }
    }

    /**
     * 完全按原版鸟巢的做法归还控制器槽。
     *
     * <p>{@code Containers.dropContentsOnDestroy} 是此处唯一正确的变体：它只在方块确实变化时
     * 才动手——因此把反应釜替换成它自己、或只是状态更新，都不会掉落任何东西——
     * 并且它读取方块实体的容器视图，对本机而言就是那一个控制器槽。
     * 手动掉落这个栈要么会漏掉该判断，要么会与基类自己的 {@code drops()} 调用重复。</p>
     */
    @Override
    public void onRemove(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState newState,
                         boolean movedByPiston) {
        // 在本方块实体消失之前解冻端口。破坏控制器是唯一不经过机器自身拆除流程的拆除方式，
        // 没有这一步，端口会保留运行中合成施加的频道锁定。
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE machine) {
            machine.onBlockRemoved();
        }
        Containers.dropContentsOnDestroy(state, newState, level, pos);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
