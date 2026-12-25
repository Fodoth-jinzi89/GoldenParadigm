package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel.Cell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * 结构预览的 3D 绘制核心，EMI 与 JEI 的场景组件共用。
 *
 * <p>不含任何查看器类型：把每个格子当作一个方块模型，用正交相机画进离屏缓冲，再按同样的矩阵
 * 做拾取。两个查看器只负责各自的输入与位置，绘制与拾取都走这里，视角数学不会出现两份。</p>
 */
public final class GPStructureSceneRenderer {

    /** 首次进入用正交相机、四十五度角看一个角；俯角略低，和主项目的默认视角一致。 */
    private static final float INITIAL_YAW = -45.0F;
    private static final float INITIAL_PITCH = -35.26F;
    private static final float MIN_SCALE = 4.0F;
    private static final float MAX_SCALE = 64.0F;

    private static final int FRAME_BORDER_COLOUR = 0xFF373737;
    private static final int FRAME_FILL_COLOUR = 0xFF8B8B8B;
    private static final int TITLE_COLOUR = 0xFF404040;

    /** 相机状态；页面切换/重置时整体复位。 */
    public static final class Camera {

        public float yaw = INITIAL_YAW;
        public float pitch = INITIAL_PITCH;
        public float zoom = 0.8F;
        public float panX;
        public float panY;

        public void reset() {
            this.yaw = INITIAL_YAW;
            this.pitch = INITIAL_PITCH;
            this.zoom = 0.8F;
            this.panX = 0.0F;
            this.panY = 0.0F;
        }
    }

    private GPStructureSceneRenderer() {
    }

    /**
     * 把场景画进给定矩形。
     *
     * @param mouseX 与矩形左上角同一坐标系的鼠标位置，用于悬停高亮
     */
    public static void render(GuiGraphics graphics, int x, int y, int width, int height,
                              @Nullable GPStructureModel model, @Nullable Component title,
                              Camera camera, @Nullable BlockPos selected,
                              int mouseX, int mouseY) {
        graphics.fill(x, y, x + width, y + height, FRAME_FILL_COLOUR);
        graphics.fill(x, y, x + width, y + 1, FRAME_BORDER_COLOUR);
        graphics.fill(x, y + height - 1, x + width, y + height, FRAME_BORDER_COLOUR);
        graphics.fill(x, y, x + 1, y + height, FRAME_BORDER_COLOUR);
        graphics.fill(x + width - 1, y, x + width, y + height, FRAME_BORDER_COLOUR);

        if (title != null) {
            graphics.drawString(Minecraft.getInstance().font, title,
                    x + 3, y - 10, TITLE_COLOUR, false);
        }

        if (model == null) {
            return;
        }

        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        var renderer = Minecraft.getInstance().getBlockRenderer();
        // 一个只回答结构内方块的假世界：CTM 的邻居判定要靠它，孤立地画一格永远连不上。
        PreviewLevel previewLevel = new PreviewLevel(model);

        float scale = scale(model, width, height, camera.zoom);
        Vector3f centre = centre(model);
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        int pixelWidth = Math.max(1, (int) (width * guiScale));
        int pixelHeight = Math.max(1, (int) (height * guiScale));

        TextureTarget target = target(pixelWidth, pixelHeight);
        target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        target.clear(Minecraft.ON_OSX);

        Matrix4f previousProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        target.bindWrite(true);
        RenderSystem.setProjectionMatrix(
                new Matrix4f().setOrtho(0.0F, width, height, 0.0F, -1000.0F, 1000.0F),
                VertexSorting.ORTHOGRAPHIC_Z);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();

        PoseStack local = new PoseStack();
        local.translate(width / 2.0F + camera.panX,
                height / 2.0F + camera.panY, 0.0F);
        local.mulPose(Axis.XP.rotationDegrees(camera.pitch));
        local.mulPose(Axis.YP.rotationDegrees(camera.yaw));
        local.scale(scale, -scale, scale);
        local.translate(-centre.x, -centre.y, -centre.z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        // 场景是负 Y 缩放，三角形绕序整体反了；只翻转正反面，不改变模型/相机，
        // 这样初始视角、拾取与平移都与原来完全一致，同时又能正常背面剔除。
        GL11.glFrontFace(GL11.GL_CW);

        for (Cell cell : model.cells()) {
            BlockState state = cell.state();
            local.pushPose();
            local.translate(cell.pos().getX(), cell.pos().getY(), cell.pos().getZ());
            var blockModel = renderer.getBlockModel(state);
            var data = blockModel.getModelData(previewLevel, cell.pos(), state,
                    ModelData.EMPTY);
            // 模型可能同时有 solid/cutout 与 translucent 层。逐层用固定类型会把半透明层
            // 当成 cutout，玻璃只剩边框；统一按「是否含半透明层」二选一，则透明层能正确
            // 混合，不透明层的贴图本身仍是不透明的。solid/cutout 走带剔除的 entityCutout，
            // 避免镂空模型的正反面共面时在旋转中互相抢深度。
            boolean translucent = blockModel.getRenderTypes(state,
                    RandomSource.create(42), data).contains(RenderType.translucent());
            // 半透明方块用带背面剔除的 entityTranslucentCull：entityTranslucent 是双面的，
            // 相邻玻璃相贴时两张内侧面都会画出来，正好共面，形成 z-fighting 闪动。
            // 也不直接用 RenderType.translucent()，它会把输出切到独立的半透明帧缓冲，
            // 在结构页的 FBO 里会画到别处，玻璃就失去颜色。
            renderer.renderSingleBlock(state, local, buffers,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    data,
                    translucent ? RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS)
                            : RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
            local.popPose();
        }
        GL11.glFrontFace(GL11.GL_CCW);
        // 拾取框保留深度测试：露在结构外的边和面可见，压在结构内部的自然被挡住。
        buffers.endBatch();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        BlockPos hovered = hoveredAt(model, x, y, width, height, camera, mouseX, mouseY);
        if (hovered != null && !hovered.equals(selected)) {
            drawVoxel(local, hovered, 0.3F, 0.6F, 1.0F);
        }
        drawVoxel(local, selected, 0.25F, 1.0F, 0.35F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();

        target.unbindWrite();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(previousProjection,
                VertexSorting.ORTHOGRAPHIC_Z);

        blit(graphics, target, x, y, width, height);

        // 恢复 GUI 的默认状态后再让 EMI/JEI 画槽位。EMI 原生槽位是在剔除开启、深度测试
        // 开启、深度写入开启的 GUI 状态下画的；场景把剔除关掉后，资源包给方块加的
        // 「反向第二层」会从背面翻出来盖住底层，图标就只剩那层蜡框。
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** 与渲染完全相同的矩阵，用于拾取。 */
    public static @Nullable BlockPos pick(GPStructureModel model, int x, int y, int width,
                                          int height, Camera camera,
                                          int mouseX, int mouseY) {
        Matrix4f inverse = new Matrix4f(transform(model, x, y, width, height, camera)).invert();
        Vector3f origin = inverse.transformPosition(new Vector3f(mouseX, mouseY, 0.0F));
        Vector3f direction = inverse.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));
        direction.normalize();

        BlockPos best = null;
        float bestDepth = Float.NEGATIVE_INFINITY;
        for (Cell cell : model.cells()) {
            float[] range = intersect(cell.pos(), origin, direction);
            if (range == null) {
                continue;
            }
            float depth;
            if (range[0] > 0.0F) {
                depth = range[0];
            } else {
                depth = Math.min(range[1], 0.0F);
            }
            if (depth > bestDepth) {
                bestDepth = depth;
                best = cell.pos();
            }
        }
        return best;
    }

    @Nullable
    private static BlockPos hoveredAt(GPStructureModel model, int x, int y, int width,
                                      int height, Camera camera, int mouseX, int mouseY) {
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) {
            return null;
        }
        return pick(model, x, y, width, height, camera, mouseX, mouseY);
    }

    private static Matrix4f transform(GPStructureModel model, int x, int y, int width,
                                      int height, Camera camera) {
        Vector3f centre = centre(model);
        return new Matrix4f()
                .translate(x + width / 2.0F + camera.panX,
                        y + height / 2.0F + camera.panY, 0.0F)
                .rotateX((float) Math.toRadians(camera.pitch))
                .rotateY((float) Math.toRadians(camera.yaw))
                .scale(scale(model, width, height, camera.zoom),
                        -scale(model, width, height, camera.zoom),
                        scale(model, width, height, camera.zoom))
                .translate(-centre.x, -centre.y, -centre.z);
    }

    private static Vector3f centre(GPStructureModel model) {
        return new Vector3f(model.width() / 2.0F, model.height() / 2.0F,
                model.depth() / 2.0F);
    }

    private static float scale(GPStructureModel model, int width, int height, float zoom) {
        float span = Math.max(model.width(), Math.max(model.height(), model.depth()));
        float fit = Math.min(width, height) / (span + 2.0F);
        return Mth.clamp(fit * zoom, MIN_SCALE, MAX_SCALE);
    }

    /** 把 FBO 的颜色贴回页面；调用方给的矩形就是绘制区域。 */
    private static void blit(GuiGraphics graphics, TextureTarget target,
                             int x, int y, int width, int height) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());

        var builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX);
        Matrix4f matrix = graphics.pose().last().pose();
        float left = x;
        float top = y;
        float right = x + width;
        float bottom = y + height;
        builder.addVertex(matrix, left, bottom, 0.0F).setUv(0.0F, 0.0F);
        builder.addVertex(matrix, right, bottom, 0.0F).setUv(1.0F, 0.0F);
        builder.addVertex(matrix, right, top, 0.0F).setUv(1.0F, 1.0F);
        builder.addVertex(matrix, left, top, 0.0F).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    /** 场景的离屏缓冲；尺寸随窗口/页面变化时重建。 */
    @Nullable
    private static TextureTarget framebuffer;

    private static TextureTarget target(int width, int height) {
        if (framebuffer == null || framebuffer.width != width || framebuffer.height != height) {
            if (framebuffer != null) {
                framebuffer.destroyBuffers();
            }
            framebuffer = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        }
        return framebuffer;
    }

    /** 1px 线宽的体素框：外框线 + 六个半透明面，紧贴整格。 */
    private static void drawVoxel(PoseStack pose, @Nullable BlockPos pos,
                                  float red, float green, float blue) {
        if (pos == null) {
            return;
        }
        var box = new AABB(pos).inflate(0.05D);
        Matrix4f matrix = pose.last().pose();
        RenderSystem.lineWidth(1.0F);
        // 选框是自建的双面几何，直接关剔除，避免绕序问题。
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var faces = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);
        float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ;
        float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        // 下、上
        quad(faces, matrix, red, green, blue, 0.35F, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
        quad(faces, matrix, red, green, blue, 0.35F, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        // 北、南
        quad(faces, matrix, red, green, blue, 0.35F, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        quad(faces, matrix, red, green, blue, 0.35F, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
        // 西、东
        quad(faces, matrix, red, green, blue, 0.35F, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
        quad(faces, matrix, red, green, blue, 0.35F, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);

        // 12 条棱：1/16 格粗的实体长条，和 Create 的蓝图选中框一个观感。
        // 和面放进同一个缓冲里，避免第二次 draw 的 GL 状态把棱吞掉。
        float thickness = 1.0F / 32.0F;
        for (float y : new float[]{y0, y1}) {
            for (float z : new float[]{z0, z1}) {
                bar(faces, matrix, red, green, blue, x0, y, z, x1, y, z, thickness, 0);
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float z : new float[]{z0, z1}) {
                bar(faces, matrix, red, green, blue, x, y0, z, x, y1, z, thickness, 1);
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float y : new float[]{y0, y1}) {
                bar(faces, matrix, red, green, blue, x, y, z0, x, y, z1, thickness, 2);
            }
        }
        BufferUploader.drawWithShader(faces.buildOrThrow());

        // 实心棱之外再补一层线段，保证任何视角都能看出 1px 边框。
        RenderSystem.lineWidth(2.0F);
        var lines = Tesselator.getInstance().begin(
                VertexFormat.Mode.DEBUG_LINES,
                DefaultVertexFormat.POSITION_COLOR);
        edge(lines, matrix, red, green, blue, x0, y0, z0, x1, y0, z0);
        edge(lines, matrix, red, green, blue, x1, y0, z0, x1, y0, z1);
        edge(lines, matrix, red, green, blue, x1, y0, z1, x0, y0, z1);
        edge(lines, matrix, red, green, blue, x0, y0, z1, x0, y0, z0);
        edge(lines, matrix, red, green, blue, x0, y1, z0, x1, y1, z0);
        edge(lines, matrix, red, green, blue, x1, y1, z0, x1, y1, z1);
        edge(lines, matrix, red, green, blue, x1, y1, z1, x0, y1, z1);
        edge(lines, matrix, red, green, blue, x0, y1, z1, x0, y1, z0);
        edge(lines, matrix, red, green, blue, x0, y0, z0, x0, y1, z0);
        edge(lines, matrix, red, green, blue, x1, y0, z0, x1, y1, z0);
        edge(lines, matrix, red, green, blue, x1, y0, z1, x1, y1, z1);
        edge(lines, matrix, red, green, blue, x0, y0, z1, x0, y1, z1);
        BufferUploader.drawWithShader(lines.buildOrThrow());
        RenderSystem.lineWidth(1.0F);
    }

    /** 从 (ax,ay,az) 到 (bx,by,bz) 的一条轴对齐长条，截面为 2*thickness。 */
    private static void bar(VertexConsumer consumer, Matrix4f matrix,
                            float red, float green, float blue,
                            float ax, float ay, float az, float bx, float by, float bz,
                            float thickness, int axis) {
        float[] min = {Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz)};
        float[] max = {Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz)};
        // 棱比半透明面更暗，否则同色叠在一起看不出来。
        red *= 0.55F;
        green *= 0.55F;
        blue *= 0.55F;
        for (int other = 0; other < 3; other++) {
            if (other == axis) {
                min[other] -= thickness;
                max[other] += thickness;
            }
        }
        box(consumer, matrix, red, green, blue, min[0], min[1], min[2],
                max[0], max[1], max[2]);
    }

    private static void box(VertexConsumer consumer, Matrix4f matrix,
                            float red, float green, float blue,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        quad(consumer, matrix, red, green, blue, 1.0F, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
        quad(consumer, matrix, red, green, blue, 1.0F, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        quad(consumer, matrix, red, green, blue, 1.0F, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        quad(consumer, matrix, red, green, blue, 1.0F, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
        quad(consumer, matrix, red, green, blue, 1.0F, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
        quad(consumer, matrix, red, green, blue, 1.0F, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix,
                             float red, float green, float blue, float alpha,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        consumer.addVertex(matrix, ax, ay, az).setColor(red, green, blue, alpha);
        consumer.addVertex(matrix, bx, by, bz).setColor(red, green, blue, alpha);
        consumer.addVertex(matrix, cx, cy, cz).setColor(red, green, blue, alpha);
        consumer.addVertex(matrix, dx, dy, dz).setColor(red, green, blue, alpha);
    }

    private static void edge(VertexConsumer consumer, Matrix4f matrix,
                             float red, float green, float blue,
                             float ax, float ay, float az, float bx, float by, float bz) {
        consumer.addVertex(matrix, ax, ay, az).setColor(red, green, blue, 1.0F);
        consumer.addVertex(matrix, bx, by, bz).setColor(red, green, blue, 1.0F);
    }

    /** 射线与单位方块求交，返回 {进入, 离开} 距离；不相交返回 null。 */
    private static float @Nullable [] intersect(BlockPos pos, Vector3f origin, Vector3f direction) {
        float tMin = Float.NEGATIVE_INFINITY;
        float tMax = Float.POSITIVE_INFINITY;
        float[] o = {origin.x, origin.y, origin.z};
        float[] d = {direction.x, direction.y, direction.z};
        float[] min = {pos.getX(), pos.getY(), pos.getZ()};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(d[axis]) < 1.0E-6F) {
                if (o[axis] < min[axis] || o[axis] > min[axis] + 1.0F) {
                    return null;
                }
                continue;
            }
            float near = (min[axis] - o[axis]) / d[axis];
            float far = (min[axis] + 1.0F - o[axis]) / d[axis];
            if (near > far) {
                float swap = near;
                near = far;
                far = swap;
            }
            tMin = Math.max(tMin, near);
            tMax = Math.min(tMax, far);
            if (tMin > tMax) {
                return null;
            }
        }
        return new float[]{tMin, tMax};
    }

    /** 预览世界的光照引擎：结构页统一用满亮度，不需要真正的光照传播。 */
    private static final class PreviewLightEngine extends LevelLightEngine {

        private PreviewLightEngine(PreviewLevel level) {
            super(new LightChunkGetter() {
                @Override
                public LightChunk getChunkForLighting(int chunkX, int chunkZ) {
                    return null;
                }

                @Override
                public BlockGetter getLevel() {
                    return level;
                }
            }, true, true);
        }

        @Override
        public int getRawBrightness(@NotNull BlockPos pos, int amount) {
            return 15;
        }

        @Override
        public LayerLightEventListener getLayerListener(@NotNull LightLayer layer) {
            return LayerLightEventListener.DummyLightLayerEventListener.INSTANCE;
        }
    }

    /** 只回答结构内格子的世界视图，供 CTM 的邻居判定使用。 */
    private static final class PreviewLevel implements BlockAndTintGetter {

        private final Map<BlockPos, BlockState> cells = new HashMap<>();
        @Nullable
        private LevelLightEngine lightEngine;

        private PreviewLevel(GPStructureModel model) {
            // 切片预览只画一层，但 CTM 仍要按整机判断邻居，贴图连接才不会跳变。
            for (Cell cell : model.allCells()) {
                this.cells.put(cell.pos(), cell.state());
            }
        }

        @Override
        public @NotNull BlockState getBlockState(@NotNull BlockPos pos) {
            return this.cells.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(@NotNull BlockPos pos) {
            return null;
        }

        @Override
        public @NotNull FluidState getFluidState(@NotNull BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public float getShade(@NotNull Direction direction, boolean shaded) {
            return shaded ? 0.8F : 1.0F;
        }

        @Override
        public @NotNull LevelLightEngine getLightEngine() {
            if (this.lightEngine == null) {
                this.lightEngine = new PreviewLightEngine(this);
            }
            return this.lightEngine;
        }

        @Override
        public int getBlockTint(@NotNull BlockPos pos, @NotNull ColorResolver resolver) {
            return -1;
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }
}
