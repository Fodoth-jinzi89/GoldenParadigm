package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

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
     * 自己写的深度状态 shard。
     *
     * <p>1.21.1 的 {@code NO_DEPTH_TEST} 对 519（GL_ALWAYS）的 setup/clear 是空操作，
     * 根本不会关闭深度测试；而 {@code RenderSystem.disableDepthTest()} 又受 Blaze3D 的
     * {@code GlStateManager.DEPTH.mode} 缓存约束（缓存认为已关闭时不会下发 GL 调用），
     * 生产整合包里还有模组直接改 GL 状态或拦截这些调用，导致高亮框仍被方块深度遮挡。
     * 这里把状态操作收进 RenderType 本身，即使缓冲在别处被 flush 也能生效。</p>
     */
    private static final RenderStateShard.DepthTestStateShard DEPTH_TEST_OFF =
            new RenderStateShard.DepthTestStateShard("always", GL11.GL_ALWAYS) {
                @Override
                public void setupRenderState() {
                    forceDepthOff();
                }

                @Override
                public void clearRenderState() {
                    forceDepthOn();
                }
            };

    /**
     * 自定义线框类型：不透明写入颜色、不写深度，深度测试由自定义 shard 直接操作 GL 关闭，
     * 使高亮框能透过方块显示；线宽与颜色由顶点决定。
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
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setTextureState(RenderStateShard.NO_TEXTURE)
                    .setDepthTestState(DEPTH_TEST_OFF)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .createCompositeState(false));

    @Nullable
    private static BlockPos target;
    @Nullable
    private static ResourceKey<Level> dimension;
    private static long expiresAt;

    private GPStructureHighlight() {
    }

    /**
     * 强制关闭深度测试并停止深度写入。
     *
     * <p>先用“开→关”把 Blaze3D 缓存与真实 GL 状态对齐（缓存认为已关闭时 {@code disableDepthTest()}
     * 不会调用 GL），再用原始 GL 调用兜底其它模组拦截 RenderSystem 或直接改状态的情况。</p>
     */
    private static void forceDepthOff() {
        RenderSystem.enableDepthTest();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthMask(false);
        if (GL11.glIsEnabled(GL11.GL_DEPTH_TEST)) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
        GL11.glDepthMask(false);
    }

    /** 恢复深度测试开启与深度写入，同时保证 Blaze3D 缓存与 GL 一致。 */
    private static void forceDepthOn() {
        GL11.glDepthMask(true);
        RenderSystem.depthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderSystem.disableDepthTest();
        RenderSystem.enableDepthTest();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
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

    /**
     * 若玩家当前位于目标方块所在维度，高亮该方块并把视角转向它的中心。
     *
     * <p>与主机界面点击「预期方块」成功时的高亮与转向行为一致。</p>
     */
    public static void highlightAndLookAt(BlockPos pos, ResourceLocation targetDimension) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null
                || !level.dimension().location().equals(targetDimension)) {
            return;
        }
        highlight(pos);
        Vec3 eye = player.getEyePosition();
        Vec3 targetCenter = Vec3.atCenterOf(pos);
        double dx = targetCenter.x - eye.x;
        double dy = targetCenter.y - eye.y;
        double dz = targetCenter.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setYHeadRot(yaw);
        player.yRotO = yaw;
        player.xRotO = pitch;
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
        try {
            VertexConsumer consumer = buffers.getBuffer(HIGHLIGHT_LINES);
            LevelRenderer.renderLineBox(pose, consumer, box, 1.0F, 0.0F, 0.0F, 1.0F);
            // endBatch 里的 RenderType 状态 shard 也会强制关闭深度测试；这里再关一次，
            // 覆盖状态被跳过（例如着色器合并渲染）或缓冲被延后 flush 的情况。
            forceDepthOff();
            buffers.endBatch(HIGHLIGHT_LINES);
        } finally {
            forceDepthOn();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            pose.popPose();
        }
    }
}
