package net.fodoth.skina.goldenparadigm.impl.client.tool;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fodoth.skina.goldenparadigm.impl.client.projector.GPProjectionClient;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffPlacement;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

/** 多格模式下，准星指向方块时绘制平面延伸的浮空方块预览。 */
public final class GPJizhiStaffPreview {

    private GPJizhiStaffPreview() {
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null || minecraft.screen != null) {
            return;
        }
        if (!holdsMultiModeStaff(player)) {
            return;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult hit)) {
            return;
        }

        BlockPos clickedPos = hit.getBlockPos();
        if (!level.isLoaded(clickedPos)) {
            return;
        }
        BlockState state = level.getBlockState(clickedPos);
        if (state.isAir()) {
            return;
        }
        Item item = state.getBlock().asItem();
        if (!(item instanceof BlockItem)) {
            return;
        }

        List<BlockPos> targets = GPJizhiStaffPlacement.extensionTargets(level, clickedPos,
                hit.getDirection(), state, GPJizhiStaffPlacement.extensionLimit());
        if (targets.isEmpty()) {
            return;
        }
        if (!GPJizhiStaffPlacement.isFreePlacement(item) && !player.hasInfiniteMaterials()) {
            int available = GPJizhiStaffPlacement.countInventoryItem(player, item);
            if (available <= 0) {
                return;
            }
            if (targets.size() > available) {
                targets = targets.subList(0, available);
            }
        }

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        BlockRenderDispatcher blockRenderer = minecraft.getBlockRenderer();
        Vec3 camera = event.getCamera().getPosition();
        for (BlockPos target : targets) {
            if (level.isLoaded(target)) {
                GPProjectionClient.renderGhost(level, pose, buffers, blockRenderer,
                        camera, target, state);
            }
        }
        buffers.endBatch();
    }

    private static boolean holdsMultiModeStaff(LocalPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        if (isMultiBuildStaff(mainHand)) {
            return true;
        }
        return isMultiBuildStaff(player.getOffhandItem());
    }

    private static boolean isMultiBuildStaff(ItemStack stack) {
        return stack.is(GPItems.JIZHI_STAFF.get())
                && GPJizhiStaffItem.isEnabled(stack, GPJizhiStaffItem.Toggle.MULTI)
                && !GPJizhiStaffItem.isEnabled(stack, GPJizhiStaffItem.Toggle.DESTROY);
    }
}
