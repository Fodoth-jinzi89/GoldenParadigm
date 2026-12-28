package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalDouble;

/**
 * 在世界中高亮一个方块位置：红色闪烁线框，持续时长随距离增长（与 ExtendedAE 一致）。
 *
 * <p>仅客户端状态，不写存档、不发包。</p>
 */
public final class GPStructureHighlight {

    private static final long BLINK_PERIOD_MS = 500L;
    private static final double MIN_DURATION_MS = 600.0D;
    private static final double MAX_MULTIPLIER = 30.0D;

    /**
     * 自定义线框类型：关闭深度测试，使高亮框能透过方块显示；线宽与颜色由顶点决定。
     */
    private static final RenderType HIGHLIGHT_LINES = RenderType.create(
            "goldenparadigm_structure_highlight",
            DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES,
            65536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3.0D)))
                    .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                    .setTextureState(RenderStateShard.NO_TEXTURE)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .createCompositeState(false));

    @Nullable
    private static BlockPos target;
    @Nullable
    private static ResourceKey<Level> dimension;
    private static long expiresAt;

    private GPStructureHighlight() {
    }

    /** 高亮一个方块位置，覆盖之前正在显示的高亮。 */
    public static void highlight(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        double distance = Math.sqrt(player.blockPosition().distSqr(pos));
        long duration = (long) (MIN_DURATION_MS
                * Math.clamp(distance, 1.0D, MAX_MULTIPLIER));
        target = pos.immutable();
        dimension = level.dimension();
        expiresAt = System.currentTimeMillis() + Math.max((long) MIN_DURATION_MS, duration);
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (target == null || dimension == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now >= expiresAt) {
            target = null;
            dimension = null;
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !level.dimension().equals(dimension)) {
            return;
        }
        // 与 ExtendedAE 相同：每 500ms 切换一次可见性。
        if (((now / BLINK_PERIOD_MS) & 1L) == 0L) {
            return;
        }

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        AABB box = new AABB(target).inflate(0.002D);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(HIGHLIGHT_LINES),
                    box, 1.0F, 0.0F, 0.0F, 1.0F);
            buffers.endBatch(HIGHLIGHT_LINES);
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            pose.popPose();
        }
    }
}
