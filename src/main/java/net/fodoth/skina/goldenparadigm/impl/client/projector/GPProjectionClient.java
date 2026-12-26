package net.fodoth.skina.goldenparadigm.impl.client.projector;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBlock;
import net.fodoth.skina.goldenparadigm.compat.mioicif.GPMioIcifBridge;
import net.fodoth.skina.goldenparadigm.compat.valkyrie.GPValkyrieBridge;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.registry.GPItems;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Map;

/**
 * 投影仪客户端：切换投影并把它画出来。
 *
 * <p>投影从来不是世界里的方块：结构每一格画成一个缩小的方块模型，已经放好的格子会把模型
 * 藏在实方块里面，于是只有缺的部分看得见。</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPProjectionClient {

    /** 与参考预览相同的缩小比例，相对一整格。 */
    private static final float PROJECTION_SCALE = 0.625F;

    /** 超过这个距离就不画了。 */
    private static final double VISIBLE_RANGE_SQR = 64.0D * 64.0D;

    private GPProjectionClient() {
    }

    /** 普通右键切换投影；潜行右键留给一键建造，左键留给重新定向。 */
    @SubscribeEvent(receiveCanceled = true)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().isShiftKeyDown()
                || !event.getItemStack().is(GPItems.PROJECTOR.get())) {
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

        if (event.getLevel().isClientSide) {
            ItemStack stack = event.getItemStack();
            GPProjection.toggle(event.getPos(), stack.getCount(),
                    GPProjectorItem.copiedStructure(stack));
        }

        // 投影仪吃掉这次右键：否则会顺手打开主机界面。
        event.setCanceled(true);
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
    }

    /** 潜行右键空气：清除投影仪上的拷贝数据与当前投影的拷贝快照。 */
    @SubscribeEvent(receiveCanceled = true)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide) {
            return;
        }
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        GPProjectorItem.CopiedStructure copied = GPProjectorItem.copiedStructure(stack);
        if (!player.isShiftKeyDown() || !stack.is(GPItems.PROJECTOR.get()) || copied == null
                || player.pick(player.blockInteractionRange(), 1.0F, false).getType()
                        != HitResult.Type.MISS) {
            return;
        }
        GPProjectorItem.clearCopiedStructure(stack);
        if (copied.equals(GPProjection.copied())) {
            GPProjection.clearCopied();
        }
        player.displayClientMessage(
                Component.translatable("message.goldenparadigm.projector.cleared")
                        .withStyle(ChatFormatting.WHITE),
                false);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            GPProjection.clear();
            return;
        }

        GPProjection.tick();

        BlockPos hostPos = GPProjection.hostPos();
        if (hostPos == null) {
            return;
        }
        if (!level.dimension().equals(GPProjection.dimension())) {
            GPProjection.clear();
            return;
        }
        if (!level.isLoaded(hostPos)) {
            return;
        }

        BlockState hostState = level.getBlockState(hostPos);
        Vec3 camera = event.getCamera().getPosition();
        if (camera.distanceToSqr(hostPos.getX() + 0.5D, hostPos.getY() + 0.5D,
                hostPos.getZ() + 0.5D) > VISIBLE_RANGE_SQR) {
            return;
        }

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        BlockRenderDispatcher blockRenderer = minecraft.getBlockRenderer();

        if (!(hostState.getBlock() instanceof AbstractGPHostBlock host)) {
            if (GPValkyrieBridge.isController(level, hostPos)) {
                for (GPValkyrieBridge.GPGhostCell cell : GPValkyrieBridge.ghostCells(level, hostPos)) {
                    if (level.isLoaded(cell.pos())) {
                        renderGhost(level, pose, buffers, blockRenderer, camera,
                                cell.pos(), cell.state());
                    }
                }
                buffers.endBatch();
                return;
            }
            if (GPMioIcifBridge.isController(level, hostPos)) {
                for (GPMioIcifBridge.GPGhostCell cell : GPMioIcifBridge.ghostCells(level, hostPos)) {
                    if (level.isLoaded(cell.pos())) {
                        renderGhost(level, pose, buffers, blockRenderer, camera,
                                cell.pos(), cell.state());
                    }
                }
                buffers.endBatch();
                return;
            }
            GPProjection.clear();
            return;
        }

        ItemStack heldStack = minecraft.player == null
                ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        if (heldStack.is(GPItems.PROJECTOR.get())) {
            GPProjectorItem.CopiedStructure heldCopied = GPProjectorItem.copiedStructure(heldStack);
            if (heldCopied != null) {
                GPProjection.setCopied(heldCopied);
            }
        }
        GPProjectorItem.CopiedStructure copied = GPProjection.copied();
        ResourceLocation hostStructure = host.structureId();
        boolean copiedMatches = copied != null && hostStructure != null
                && copied.structure().equals(hostStructure);

        ResourceLocation structure;
        Map<BlockPos, Block> edits = Map.of();
        if (level.getBlockEntity(hostPos) instanceof AbstractGPHostBE machine) {
            int current = machine.structureTier();
            int held = heldProjectorCount(minecraft);
            GPProjection.setProjectorCount(held);
            int tier;
            if (copiedMatches && machine.hasTier(copied.tier())) {
                tier = copied.tier();
                edits = copied.edits();
            } else {
                int wanted = AbstractGPHostBE.tierForProjectorCount(GPProjection.projectorCount());
                tier = wanted > current && machine.hasTier(wanted) ? wanted : current;
            }
            structure = machine.patternIdForTier(tier);
        } else {
            structure = hostStructure;
            if (copiedMatches && copied.tier() == 1) {
                edits = copied.edits();
            }
        }
        GPStructurePattern layout = structure == null ? null : GPStructurePatterns.layout(structure);
        if (layout == null) {
            return;
        }

        Direction facing = hostState.getValue(AbstractGPHostBlock.FACING);
        Direction forwards = GPStructureOrientation.patternForwards(facing);
        Direction up = GPStructureOrientation.up(facing, hostState.getValue(AbstractGPHostBlock.ROLL));
        boolean mirrored = hostState.getValue(AbstractGPHostBlock.MIRRORED);

        GPStructureMaster master = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(hostPos, forwards, up, mirrored,
                master.column(), layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    if (column == master.column() && layer == master.layer()
                            && row == master.row()) {
                        continue;
                    }
                    char symbol = layout.symbolAt(column, layer, row);
                    Block edit = edits.get(new BlockPos(column, layer, row));
                    // 用建造器同一套解析：结构文件声明的状态、tag 机壳与朝向都按机器朝向展开。
                    // 只拿 Block 再包成 ItemStack 会丢掉 state，投影就会永远画默认朝向。
                    BlockState ghost = edit != null
                            ? GPStructureBuilder.stateFor(layout, symbol, edit,
                                    forwards.getOpposite(), mirrored)
                            : GPStructureBuilder.stateFor(layout, symbol,
                                    forwards.getOpposite(), mirrored);
                    if (ghost == null) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, mirrored,
                            layout.height(), layout.depth(), column, layer, row);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    // 这一格已经满足结构要求时立刻撤掉投影；不要等实方块把缩小的 ghost
                    // 挡住，尤其镂空/透明方块会一直露出来。
                    if (layout.matches(symbol, level.getBlockState(pos))) {
                        continue;
                    }
                    renderGhost(level, pose, buffers, blockRenderer, camera, pos, ghost);
                }
            }
        }

        buffers.endBatch();
    }

    public static void renderGhost(ClientLevel level, PoseStack pose,
                                    MultiBufferSource buffers,
                                    BlockRenderDispatcher blockRenderer,
                                    Vec3 camera, BlockPos pos, BlockState ghost) {
        pose.pushPose();
        pose.translate(pos.getX() + 0.5D - camera.x,
                pos.getY() + 0.5D - camera.y,
                pos.getZ() + 0.5D - camera.z);
        pose.scale(PROJECTION_SCALE, PROJECTION_SCALE, PROJECTION_SCALE);
        // 方块模型以 0..1 为坐标，上面已经移到格心；再退半格才是以格心缩放。
        pose.translate(-0.5D, -0.5D, -0.5D);
        int light = LevelRenderer.getLightColor(level, pos);
        var blockModel = blockRenderer.getBlockModel(ghost);
        var data = blockModel.getModelData(level, pos, ghost, ModelData.EMPTY);
        blockRenderer.renderSingleBlock(ghost, pose, buffers, light,
                OverlayTexture.NO_OVERLAY, data, null);
        pose.popPose();
    }

    private static int heldProjectorCount(Minecraft minecraft) {
        if (minecraft.player == null) {
            return 0;
        }
        var held = minecraft.player.getMainHandItem();
        return held.is(GPItems.PROJECTOR.get()) ? held.getCount() : 0;
    }
}
