package net.fodoth.skina.goldenparadigm.event;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockOrientation;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPattern;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPatterns;
import net.fodoth.skina.goldenparadigm.multiblock.projector.GPMultiblockBuilder;
import net.fodoth.skina.goldenparadigm.multiblock.machine.block.GPBasicChemicalReactorBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPBasicChemicalReactorBE;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!isProjector(player.getMainHandItem())) {
            return;
        }
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (!(state.getBlock() instanceof GPBasicChemicalReactorBlock)) {
            return;
        }

        if (player.isShiftKeyDown()) {
            // 潜行右键是建造手势；只在服务端真正动手，客户端只需别让界面打开。
            if (!event.getLevel().isClientSide) {
                build(event.getLevel(), event.getPos(), player);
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
        if (!(state.getBlock() instanceof GPBasicChemicalReactorBlock)) {
            return;
        }

        Direction face = event.getFace();
        if (face == null) {
            face = player.getDirection().getOpposite();
        }
        BlockState rotated = rotateHost(state, face, player.isShiftKeyDown());

        if (!level.isClientSide) {
            level.setBlock(pos, rotated, 3);
            if (level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE machine) {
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
            return state.setValue(GPBasicChemicalReactorBlock.MIRRORED,
                    !state.getValue(GPBasicChemicalReactorBlock.MIRRORED));
        }
        Direction facing = state.getValue(GPBasicChemicalReactorBlock.FACING);
        if (clickedFace != facing) {
            return state.setValue(GPBasicChemicalReactorBlock.FACING, clickedFace);
        }
        int roll = state.getValue(GPBasicChemicalReactorBlock.ROLL);
        return state.setValue(GPBasicChemicalReactorBlock.ROLL, (roll + 1) % 4);
    }

    private static boolean isProjector(ItemStack stack) {
        return stack.is(GPItems.PROJECTOR.get());
    }

    /** 按背包里的机壳把结构补全；端口格留给玩家。 */
    private static void build(Level level, BlockPos pos, Player player) {
        BlockState state = level.getBlockState(pos);
        MultiblockPattern layout = layoutOf(state);
        if (layout == null) {
            player.displayClientMessage(
                    Component.translatable("gui.goldenparadigm.chemical_reactor.build_no_casing"),
                    true);
            return;
        }
        Direction forwards = MultiblockOrientation.patternForwards(
                state.getValue(GPBasicChemicalReactorBlock.FACING));
        Direction up = MultiblockOrientation.up(
                state.getValue(GPBasicChemicalReactorBlock.FACING), state.getValue(GPBasicChemicalReactorBlock.ROLL));

        GPMultiblockBuilder.Result result = GPMultiblockBuilder.build(
                level, pos, layout, forwards, up, state.getValue(GPBasicChemicalReactorBlock.MIRRORED), player);
        if (result.placed() > 0) {
            player.displayClientMessage(Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.built", result.placed())
                    .withStyle(ChatFormatting.GREEN), true);
            if (level.getBlockEntity(pos) instanceof GPBasicChemicalReactorBE machine) {
                machine.refreshStructure();
            }
        } else {
            player.displayClientMessage(
                    Component.translatable("gui.goldenparadigm.chemical_reactor.build_no_casing")
                            .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    @Nullable
    private static MultiblockPattern layoutOf(BlockState state) {
        if (!(state.getBlock() instanceof GPBasicChemicalReactorBlock host)) {
            return null;
        }
        ResourceLocation id = host.structureId();
        return id == null ? null : MultiblockPatterns.layout(id);
    }
}
