package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.tier.GPColorTier;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * 本模组自有多方块的端口，用来取代 GT 原实现的端口方块。
 *
 * <p>GT 原实现的端口是三个完全重合的立方体，窗口由壳体纹理提供，因此无法换皮：同样深度的实心
 * 机壳会遮住图标，而每一种绕过去的做法都不得不同时修改两条渲染路径。这个方块按本模组其他自带
 * 部件的方式建模——一个实心壳立方体，图标与等级环作为平面覆盖层，比正面凸出几分之一像素。
 * GT 原实现的渲染器完全不参与。</p>
 *
 * <p>只有正面可用。端口嵌在墙里，其余五面是埋着的，因此能力只朝朝向那一侧暴露。</p>
 */
public abstract class AbstractGPPortBlock extends BaseEntityBlock implements ICTConnectedBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    /**
     * 机壳下标表里排在等级机壳之前的通用机壳数量：PE、PP、铝。
     *
     * <p>这里数的是机壳表的排布，而不是表本身——表属于实现方的注册表，api 包只约定它的结构：
     * 先是三种通用机壳，然后按共用阶梯的顺序每级一种。</p>
     */
    private static final int GENERIC_CASING_COUNT = 3;

    /**
     * {@link #CASING} 可取的下标个数：通用机壳加上每个等级的机壳。
     *
     * <p>方块状态的上界必须与实现方的机壳表等长，否则下标会越界。两端各自从同一份等级枚举算出来，
     * 所以新增一个电压等级两处会一起变长；新增一种通用机壳则要同时改 {@link #GENERIC_CASING_COUNT}
     * 与那张表。</p>
     */
    public static final int CASING_COUNT = GENERIC_CASING_COUNT + GPColorTier.values().length;

    /**
     * 该端口面板用哪种机壳绘制，取值是机壳表的下标。
     *
     * <p>放进方块状态，是因为挑选某个面所用图集的连接纹理钩子只拿得到状态。状态里存的是下标而不
     * 是方块，这样同一份状态在服务端与客户端都能解释；下标翻成方块由 {@link #casingAt(int)} 完成，
     * 那张表属于实现方。</p>
     */
    public static final IntegerProperty CASING = IntegerProperty.create("casing", 0, CASING_COUNT - 1);

    private final GPPortKind kind;
    private final GPPortMode mode;
    /**
     * 该方块注册时所属的等级。
     *
     * <p>用字段而不是方块状态值：每个等级都是独立的方块，所以等级在实例上是固定的，永不改变。
     * 不放进状态也意味着物品与方块不会对彼此属于哪个等级产生分歧。</p>
     */
    private final GPPortTier tier;
    private final MapCodec<AbstractGPPortBlock> codec;

    protected AbstractGPPortBlock(Properties properties, GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        super(properties);
        this.kind = kind;
        this.mode = mode;
        this.tier = tier;
        // codec 必须闭包捕获本实例的 kind、mode 与 tier：它们按注册方块固定，不属于序列化状态，
        // 所以反射式 codec 无法重建它们。
        this.codec = simpleCodec(propertiesIn -> createPort(propertiesIn, kind, mode, tier));
        // 面板初始用本端口自身等级的壳体，而不是通用壳体：舱室在物品上写明了电压，
        // 所以未成形的它应当看起来就是那个等级。在它周围成型的机器会通过 applyCasingToPorts
        // 覆盖这一点，拆解时再恢复成同一等级的壳体。
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(CASING, tierShellIndex(tier)));
    }

    /** 由具体方块类创建同配置的实例；codec 需要它能重建方块。 */
    protected abstract AbstractGPPortBlock createPort(Properties properties, GPPortKind kind,
                                                    GPPortMode mode, GPPortTier tier);

    /** 由具体方块类提供方块实体。 */
    protected abstract AbstractGPPortBE createBlockEntity(BlockPos pos, BlockState state);

    /**
     * 某个等级用的机体机壳在机壳表里的下标。
     *
     * <p>默认实现紧跟通用机壳之后按共用阶梯的顺序排：{@code 3 + 级别}。实现方若把等级机壳排成
     * 别的次序，覆盖这里即可——方块状态只存下标，从不假设表怎么排。</p>
     *
     * <p>构造时就会被调用（用于给出默认状态），那时子类的字段还没初始化，所以覆写不应依赖它们。</p>
     */
    protected int tierShellIndex(GPPortTier tier) {
        return GENERIC_CASING_COUNT + tier.colours().ordinal();
    }

    /**
     * 下标对应的机壳方块。
     *
     * <p>默认返回端口自己：面板至少会画出它自身的贴图，而不是空气。实现方应覆盖为本模组的机壳，
     * 并保证下标范围与 {@link #CASING_COUNT} 一致。</p>
     */
    protected Block casingAt(int index) {
        return this;
    }

    /**
     * 这个方块实体类型是否属于端口。
     *
     * <p>只有真正的端口实体才会被 tick，所以这里的默认实现接受任何类型；类型检查只是省掉在
     * 别的实体类型上白建一个 ticker。实现方应覆盖为只认自己注册的那个端口类型。</p>
     */
    protected boolean isPortBlockEntityType(BlockEntityType<?> type) {
        return true;
    }

    public GPPortKind kind() {
        return this.kind;
    }

    public GPPortMode mode() {
        return this.mode;
    }

    /** 该方块所属的电压等级。 */
    public GPPortTier portTier() {
        return this.tier;
    }

    /**
     * 状态的画板所用的机壳方块。
     *
     * <p>端口以外的状态返回 {@code null}，与
     * {@link ICTConnectedBlock#casingOf(BlockState)} 一致——想知道任意方块画什么，那里才是入口。</p>
     */
    public static Block casingOf(BlockState state) {
        return state.getBlock() instanceof AbstractGPPortBlock port ? port.casing(state) : null;
    }

    @Override
    public Block casing(BlockState state) {
        return state.hasProperty(CASING)
                ? casingAt(state.getValue(CASING))
                : casingAt(0);
    }


    @Override
    protected @NotNull MapCodec<? extends BaseEntityBlock> codec() {
        return this.codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CASING);
    }

    @Override
    protected @NotNull RenderShape getRenderShape(@NotNull BlockState state) {
        // 模型负责画出壳体、图标与色环；不涉及方块实体渲染器。
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return createBlockEntity(pos, state);
    }

    /**
     * 端口需要 tick，激活的端口才能穿透它的正面。
     *
     * <p>只有服务端有意义：穿透会移动真实内容，客户端副本若也这么做，每次传输都会被翻倍。
     * 铺在哪个方块实体类型上由 {@link #isPortBlockEntityType(BlockEntityType)} 决定，类型本身属于
     * 注册表，不在 api 包里。</p>
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        if (level.isClientSide || !isPortBlockEntityType(type)) {
            return null;
        }
        return (tickingLevel, pos, tickingState, blockEntity) -> {
            if (blockEntity instanceof AbstractGPPortBE port) {
                port.serverTick();
            }
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected @NotNull BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror) {
        // 默认实现已经按 facing 的镜像旋转处理；直接复用，避免调用已弃用的 BlockState#rotate。
        return super.mirror(state, mirror);
    }

    /**
     * 打开端口自身的窗口。
     *
     * <p>只在服务端打开：菜单在那里构建，客户端收到的是 id，两侧都打开会产生两个容器。
     * 交互在两侧都回报成功，这样挥臂动画看起来一致。</p>
     */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, Level level, @NotNull BlockPos pos,
                                                        @NotNull Player player, @NotNull BlockHitResult hit) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof AbstractGPPortBE port
                && player instanceof ServerPlayer serverPlayer) {
            // 种类与槽位数在这里写入，取自服务端自己的实体。客户端无法可靠地推出来：
            // 它得读自己那份实体副本，而那份副本只会被告知物品堆叠，从不涉及布局。
            serverPlayer.openMenu(port, buffer -> {
                buffer.writeBlockPos(pos);
                buffer.writeEnum(port.kind());
                buffer.writeVarInt(port.itemHandler() == null
                        ? 0 : Objects.requireNonNull(port.itemHandler()).getSlots());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 掉落端口的内容，方式与机器掉落控制器槽位相同。
     *
     * <p>与控制器用的是同一个辅助方法、同一道守卫：{@code Containers.dropContentsOnDestroy}
     * 只在方块真正改变时才动作，所以状态更新不会掉落任何东西。内容在这里通过容器视图取出，
     * 而不是在掉落那一刻才取，因为它们必须先被打包成物质团——逐个槽位掉落会把舱室的整个库存
     * 撒一地。</p>
     *
     * <p>流体的打包方式相同，从储罐取出。能量刻意不携带：被打掉的舱室只会以舱室本身回来，
     * 因为电量没有可以随行的物品。</p>
     */
    @Override
    public void onRemove(BlockState state, @NotNull Level level, @NotNull BlockPos pos, BlockState newState,
                         boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof AbstractGPPortBE port) {
            port.dropContentsPacked();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * 把端口作为物品掉落，并带上玩家给它起的名字。
     *
     * <p>战利品表做不到这一点：它产出的是不带任何组件的普通物品，改过名的端口会以默认名字回来。
     * 在这里替换掉落物，是唯一还握有方块实体、能读到名字的地方。</p>
     *
     * <p>只有名字被带过去。端口的内容、等级与频道属于它的工作状态，而物品应当是一个空白部件——
     * 重新放置时这些字段会由实体自身的默认值重置。</p>
     */
    @Override
    public void playerDestroy(Level level, @NotNull Player player, @NotNull BlockPos pos, @NotNull BlockState state,
                              @Nullable BlockEntity blockEntity, @NotNull ItemStack tool) {
        if (!level.isClientSide
                && blockEntity instanceof AbstractGPPortBE port
                && port.getCustomName() != null) {
            ItemStack drop = new ItemStack(this);
            drop.set(DataComponents.CUSTOM_NAME, port.getCustomName());
            popResource(level, pos, drop);
            return;
        }
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    @Override
    public void setPlacedBy(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state,
                            @Nullable LivingEntity placer, @NotNull ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        // 从物品把名字带过来，这样以自定义名字拾起的端口放回去还带着它。
        // 物品没有名字时使用方块自身的默认值。
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null && level.getBlockEntity(pos) instanceof AbstractGPPortBE port) {
            port.setCustomName(name);
        }
    }

    /** 状态对应的方块等级，以 GT 原实现的枚举表示。供结构扫描使用。 */
    public static GPPortTier tierOf(BlockState state) {
        return state.getBlock() instanceof AbstractGPPortBlock port
                ? port.portTier() : GPPortTier.values()[0];
    }
}
