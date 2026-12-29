package net.fodoth.skina.goldenparadigm.event;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuildResult;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.compat.mioicif.GPMioIcifBridge;
import net.fodoth.skina.goldenparadigm.compat.valkyrie.GPValkyrieBridge;
import net.fodoth.skina.goldenparadigm.impl.common.command.GPCalcCommand;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.impl.common.host.GPAccidentNoticeStore;
import net.fodoth.skina.goldenparadigm.network.packet.S2CHighlightBlockPacket;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 投影仪对主机的通用交互：左键重新定向、潜行右键一键建造、普通右键拦下开界面。
 *
 * <p>普通右键在客户端还要切换投影；那部分在 {@code GPProjectionClient} 里，并且监听
 * {@code receiveCanceled}，所以这里先取消也不会把切换一起吞掉。</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID)
public final class GPCommonEvents {

    private GPCommonEvents() {
    }

    /** 聊天中点击跳电坐标执行的内部命令：只让对应玩家高亮并转向该方块。 */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        GPCalcCommand.register(event.getDispatcher());
        event.getDispatcher().register(
                Commands.literal("goldenparadigm")
                        .then(Commands.literal("highlight")
                                .requires(source -> source.getPlayer() != null)
                                .then(Commands.argument("x", IntegerArgumentType.integer())
                                        .then(Commands.argument("y", IntegerArgumentType.integer())
                                                .then(Commands.argument("z",
                                                                IntegerArgumentType.integer())
                                                        .then(Commands.argument(
                                                                        "dimension",
                                                                        ResourceLocationArgument.id())
                                                                .executes(
                                                                        GPCommonEvents::highlightBlock))))))
                        .then(Commands.literal("power_trip_details")
                                .requires(source -> source.getPlayer() != null)
                                .then(Commands.argument(
                                                "id", StringArgumentType.word())
                                        .executes(GPCommonEvents::powerTripDetails))));
    }

    private static int powerTripDetails(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        UUID detailId;
        try {
            detailId = UUID.fromString(StringArgumentType.getString(context, "id"));
        } catch (IllegalArgumentException invalid) {
            return 0;
        }
        return GPAccidentNoticeStore.sendDetails(player, detailId) ? 1 : 0;
    }

    private static int highlightBlock(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        BlockPos pos = new BlockPos(
                IntegerArgumentType.getInteger(context, "x"),
                IntegerArgumentType.getInteger(context, "y"),
                IntegerArgumentType.getInteger(context, "z"));
        ResourceLocation dimension = ResourceLocationArgument.getId(context, "dimension");
        PacketDistributor.sendToPlayer(player, new S2CHighlightBlockPacket(pos, dimension));
        return 1;
    }

    /** 玩家上线时补发离线期间发生的跳电事故通知。 */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GPAccidentNoticeStore.sendPending(player);
        }
    }

    /** 每 tick 检查无主跳电通知是否到 10 秒重试点。 */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        GPAccidentNoticeStore.retryOwnerless(event.getServer());
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (held.is(GPItems.JIZHI_STAFF.get())
                && GPJizhiStaffItem.isEnabled(held, GPJizhiStaffItem.Toggle.SNEAK_INVERT)) {
            event.setUseBlock(player.isSecondaryUseActive() ? TriState.TRUE : TriState.FALSE);
            return;
        }
        if (!isProjector(player.getMainHandItem())) {
            return;
        }
        BlockState state = event.getLevel().getBlockState(event.getPos());
        boolean ours = state.getBlock() instanceof AbstractGPHostBlock;
        boolean valkyrie = !ours
                && GPValkyrieBridge.isController(event.getLevel(), event.getPos());
        boolean mio = !ours && !valkyrie
                && GPMioIcifBridge.isController(event.getLevel(), event.getPos());
        if (!ours && !valkyrie && !mio) {
            return;
        }

        if (player.isShiftKeyDown()) {
            // 潜行右键是建造手势；只在服务端真正动手，客户端只需别让界面打开。
            if (!event.getLevel().isClientSide) {
                if (ours) {
                    build(event.getLevel(), event.getPos(), player);
                } else if (valkyrie) {
                    GPValkyrieBridge.build(event.getLevel(), player, event.getPos());
                } else {
                    GPMioIcifBridge.build(event.getLevel(), player, event.getPos());
                }
            }
            event.setCanceled(true);
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
            return;
        }

        // 普通右键由投影仪接管：客户端会切换投影，两边都不能再落到主机界面上。
        event.setCanceled(true);
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
    }

    /** 潜行右键空气：清除投影仪上的拷贝数据。客户端另由投影仪客户端清掉投影快照。 */
    @SubscribeEvent(receiveCanceled = true)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        if (!player.isShiftKeyDown() || !isProjector(held)
                || GPProjectorItem.copiedStructure(held) == null
                || player.pick(player.blockInteractionRange(), 1.0F, false).getType()
                        != HitResult.Type.MISS) {
            return;
        }
        if (!event.getLevel().isClientSide) {
            GPProjectorItem.clearCopiedStructure(held);
            player.containerMenu.broadcastChanges();
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }
        Player player = event.getEntity();
        if (!isProjector(player.getMainHandItem())) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof AbstractGPPortBlock) {
            // 端口没有镜像与 roll：点哪个面就把那个面变成正面；点正面保持不动。
            Direction face = event.getFace();
            if (face == null) {
                face = player.getDirection().getOpposite();
            }
            if (!level.isClientSide && face != state.getValue(AbstractGPPortBlock.FACING)) {
                level.setBlock(pos, state.setValue(AbstractGPPortBlock.FACING, face), 3);
            }
            event.setCanceled(true);
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
            return;
        }
        if (!(state.getBlock() instanceof AbstractGPHostBlock)) {
            // 外部主机不参与本模组的镜像/roll，但投影仪左键也不能把它挖掉。
            boolean external = GPValkyrieBridge.isController(level, pos)
                    || GPMioIcifBridge.isController(level, pos);
            if (external) {
                if (!level.isClientSide) {
                    GPMioIcifBridge.rotate(level, pos, event.getFace());
                }
                event.setCanceled(true);
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
            }
            return;
        }

        Direction face = event.getFace();
        if (face == null) {
            face = player.getDirection().getOpposite();
        }
        BlockState rotated = rotateHost(state, face, player.isShiftKeyDown());

        if (!level.isClientSide) {
            level.setBlock(pos, rotated, 3);
            if (level.getBlockEntity(pos) instanceof AbstractGPHostBE machine) {
                // 朝向变了，旧结构的匹配不再成立，必须重新扫一次。
                machine.reorient();
            }
        }

        // 取消点击，否则左键还会把这个主机挖掉。
        event.setCanceled(true);
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
    }

    /** 潜行切镜像；点别的面把那一面变成正面；点正面则 roll 加一。 */
    private static @NotNull BlockState rotateHost(BlockState state, Direction clickedFace, boolean mirror) {
        if (mirror) {
            return state.setValue(AbstractGPHostBlock.MIRRORED,
                    !state.getValue(AbstractGPHostBlock.MIRRORED));
        }
        Direction facing = state.getValue(AbstractGPHostBlock.FACING);
        if (clickedFace != facing) {
            return state.setValue(AbstractGPHostBlock.FACING, clickedFace);
        }
        int roll = state.getValue(AbstractGPHostBlock.ROLL);
        return state.setValue(AbstractGPHostBlock.ROLL, (roll + 1) % 4);
    }

    private static boolean isProjector(ItemStack stack) {
        return stack.is(GPItems.PROJECTOR.get());
    }

    /** 按背包里的机壳把结构补全；端口格留给玩家。 */
    private static void build(Level level, BlockPos pos, Player player) {
        BlockState state = level.getBlockState(pos);
        AbstractGPHostBE machine = level.getBlockEntity(pos) instanceof AbstractGPHostBE host
                ? host : null;
        ItemStack held = player.getMainHandItem();
        GPProjectorItem.CopiedStructure copied = GPProjectorItem.copiedStructure(held);
        ResourceLocation hostStructure = state.getBlock() instanceof AbstractGPHostBlock host
                ? host.structureId() : null;
        boolean copiedMatches = copied != null && hostStructure != null
                && copied.structure().equals(hostStructure);
        int currentTier = machine == null
                ? AbstractGPHostBE.DEFAULT_STRUCTURE_TIER : machine.structureTier();
        boolean useCopied = copiedMatches
                && (machine == null ? copied.tier() == 1 : machine.hasTier(copied.tier()))
                && !(machine != null && machine.isFormed() && copied.tier() < currentTier);
        int wantedTier = useCopied
                ? copied.tier()
                : AbstractGPHostBE.tierForProjectorCount(held.getCount());
        int tier = useCopied
                ? copied.tier()
                : wantedTier > currentTier && machine != null && machine.hasTier(wantedTier)
                        ? wantedTier : currentTier;
        Map<BlockPos, Block> edits = useCopied ? copied.edits() : Map.of();
        // 已成型的一级主机也允许直接升级：把旧形状的格子交给建造器原地替换，
        // 否则二级要用的线圈格会被一级的机壳占住，建造器只会跳过它。
        Set<BlockPos> upgradeCells = machine != null && tier > currentTier && machine.isFormed()
                ? Set.copyOf(machine.formedStructureCells()) : Set.of();
        GPStructurePattern layout = layoutOf(state, machine, tier);
        if (layout == null) {
            player.displayClientMessage(
                    Component.translatable("gui.goldenparadigm.chemical_reactor.build_no_casing"),
                    true);
            return;
        }
        Direction forwards = GPStructureOrientation.patternForwards(
                state.getValue(AbstractGPHostBlock.FACING));
        Direction up = GPStructureOrientation.up(
                state.getValue(AbstractGPHostBlock.FACING), state.getValue(AbstractGPHostBlock.ROLL));

        GPStructureBuildResult result = GPStructureBuilder.build(
                level, pos, layout, forwards, up, state.getValue(AbstractGPHostBlock.MIRRORED),
                player, upgradeCells, edits);
        if (machine != null) {
            // 先让世界按目标层级补齐，再提交层级；提交会清掉旧形状并要求重扫。
            machine.setStructureTier(tier);
            machine.refreshStructure();
        }
        if (result.placed() > 0) {
            player.displayClientMessage(Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.built", result.placed())
                    .withStyle(ChatFormatting.GREEN), true);
        } else if (result.missing() > 0) {
            // 只有真的因为材料不足才报“没有机壳”；创造模式或结构已经补齐时 placed 也会是 0，
            // 那不代表背包缺料。
            player.displayClientMessage(
                    Component.translatable("gui.goldenparadigm.chemical_reactor.build_no_casing")
                            .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    @Nullable
    private static GPStructurePattern layoutOf(BlockState state, @Nullable AbstractGPHostBE machine,
                                               int tier) {
        if (machine != null) {
            return GPStructurePatterns.layout(machine.patternIdForTier(tier));
        }
        if (!(state.getBlock() instanceof AbstractGPHostBlock host)) {
            return null;
        }
        ResourceLocation id = host.structureId();
        return id == null ? null : GPStructurePatterns.layout(id);
    }
}
