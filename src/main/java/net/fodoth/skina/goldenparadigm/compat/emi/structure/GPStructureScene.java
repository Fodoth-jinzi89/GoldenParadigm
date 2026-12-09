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
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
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
import net.minecraft.Util;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 结构预览的 3D 场景：在 EMI 页面里直接画真实方块模型。
 *
 * <p>原实现用 LDLib2 的 {@code Scene}（一个真实的 {@code Level} 加上它自己的相机）。这里不依赖
 * 那个库：把每个格子当作一个方块模型，用一个正交相机画进 GUI，并对同一套矩阵做拾取。</p>
 *
 * <p>拖动旋转、滚轮缩放、点击选格。输入事件由 {@code GPReactionScrollMixin} 转发——EMI 的
 * 组件基类没有滚轮/拖动钩子。</p>
 */
public class GPStructureScene extends Widget {

    /** 首次进入用正交相机、四十五度角看一个角；俯角略低，和主项目的默认视角一致。 */
    private static final float INITIAL_YAW = -45.0F;
    private static final float INITIAL_PITCH = -35.26F;
    private static final float MIN_SCALE = 4.0F;
    private static final float MAX_SCALE = 64.0F;

    private final int x;
    private final int y;
    private final int width;
    private final int height;

    @Nullable
    private GPStructureModel model;
    @Nullable
    private String title;

    private float yaw = INITIAL_YAW;
    private float pitch = INITIAL_PITCH;
    private float zoom = 0.8F;
    /** 右键平移的屏幕偏移，像素。 */
    private float panX;
    private float panY;

    @Nullable
    private BiConsumer<BlockPos, Direction> selectionListener;

    @Nullable
    private BlockPos selected;

    /** 打开页面时的那一下点击不应该落到场景里，否则会凭空选中一格。 */
    private long ignoreClicksUntil;

    public GPStructureScene(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void setModel(@Nullable GPStructureModel model, @Nullable String title) {
        this.model = model;
        this.title = title;
        this.yaw = INITIAL_YAW;
        this.pitch = INITIAL_PITCH;
        this.zoom = 0.8F;
        this.panX = 0.0F;
        this.panY = 0.0F;
        this.selected = null;
        this.ignoreClicksUntil = Util.getMillis() + 200L;
    }

    public void onSelected(BiConsumer<BlockPos, Direction> listener) {
        this.selectionListener = listener;
    }

    @Nullable
    public GPStructureModel model() {
        return this.model;
    }

    public boolean replaceCell(BlockPos pos, Block block) {
        return this.model != null && this.model.replace(pos, block);
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, this.width, this.height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(this.x, this.y, this.x + this.width, this.y + this.height, 0xFF8B8B8B);
        graphics.fill(this.x, this.y, this.x + this.width, this.y + 1, 0xFF373737);
        graphics.fill(this.x, this.y + this.height - 1, this.x + this.width,
                this.y + this.height, 0xFF373737);
        graphics.fill(this.x, this.y, this.x + 1, this.y + this.height, 0xFF373737);
        graphics.fill(this.x + this.width - 1, this.y, this.x + this.width,
                this.y + this.height, 0xFF373737);

        if (this.title != null) {
            graphics.drawString(Minecraft.getInstance().font,
                    Component.translatable(this.title),
                    this.x + 3, this.y - 10, 0xFF404040, false);
        }

        GPStructureModel current = this.model;
        if (current == null) {
            return;
        }

        MultiBufferSource.BufferSource buffers =
                Minecraft.getInstance().renderBuffers().bufferSource();
        var renderer = Minecraft.getInstance().getBlockRenderer();
        // 一个只回答结构内方块的假世界：CTM 的邻居判定要靠它，孤立地画一格永远连不上。
        PreviewLevel previewLevel = new PreviewLevel(current);

        float scale = scale(current);
        Vector3f centre = centre(current);
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        int pixelWidth = Math.max(1, (int) (this.width * guiScale));
        int pixelHeight = Math.max(1, (int) (this.height * guiScale));

        TextureTarget target = target(pixelWidth, pixelHeight);
        target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        target.clear(Minecraft.ON_OSX);

        Matrix4f previousProjection = new Matrix4f(
                RenderSystem.getProjectionMatrix());
        target.bindWrite(true);
        RenderSystem.setProjectionMatrix(
                new Matrix4f().setOrtho(0.0F, this.width, this.height, 0.0F, -1000.0F, 1000.0F),
                VertexSorting.ORTHOGRAPHIC_Z);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();

        PoseStack local = new PoseStack();
        local.translate(this.width / 2.0F + this.panX,
                this.height / 2.0F + this.panY, 0.0F);
        local.mulPose(Axis.XP.rotationDegrees(this.pitch));
        local.mulPose(Axis.YP.rotationDegrees(this.yaw));
        local.scale(scale, -scale, scale);
        local.translate(-centre.x, -centre.y, -centre.z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        for (Cell cell : current.cells()) {
            BlockState state = cell.state();
            local.pushPose();
            local.translate(cell.pos().getX(), cell.pos().getY(), cell.pos().getZ());
            var model = renderer.getBlockModel(state);
            var data = model.getModelData(previewLevel, cell.pos(), state,
                    ModelData.EMPTY);
            renderer.renderSingleBlock(state, local, buffers,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    data,
                    NO_CULL);
            local.popPose();
        }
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
        BlockPos hovered = hoveredAt(current, mouseX, mouseY);
        if (hovered != null && !hovered.equals(this.selected)) {
            drawVoxel(local, hovered, 0.3F, 0.6F, 1.0F);
        }
        drawVoxel(local, this.selected, 0.25F, 1.0F, 0.35F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();

        target.unbindWrite();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(previousProjection,
                VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.enableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        blit(graphics, target);
    }

    /** 把 FBO 的颜色贴回页面；场景坐标就是页面像素，不需要再缩放。 */
    private void blit(GuiGraphics graphics, TextureTarget target) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(
                GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0,
                target.getColorTextureId());

        var builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX);
        Matrix4f matrix = graphics.pose().last().pose();
        float left = this.x;
        float top = this.y;
        float right = this.x + this.width;
        float bottom = this.y + this.height;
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

    /** 不剔除背面的方块渲染类型；负缩放的 GUI 场景必须用它。 */
    private static final RenderType NO_CULL =
            RenderType.entityCutoutNoCull(
                    InventoryMenu.BLOCK_ATLAS);

    /** 1px 线宽的体素框：外框线 + 六个半透明面，紧贴整格。 */
    private void drawVoxel(PoseStack pose, @Nullable BlockPos pos,
                           float red, float green, float blue) {
        if (pos == null) {
            return;
        }
        var box = new AABB(pos).inflate(0.05D);
        Matrix4f matrix = pose.last().pose();
        RenderSystem.lineWidth(1.0F);
        // 负缩放的场景里绕序是反的，背面剔除会把面全剔掉；这里显式关掉。
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        RenderSystem.setShader(
                GameRenderer::getPositionColorShader);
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

    private static void quad(VertexConsumer consumer, Matrix4f matrix,
                             float red, float green, float blue,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        consumer.addVertex(matrix, ax, ay, az).setColor(red, green, blue, 0.35F);
        consumer.addVertex(matrix, bx, by, bz).setColor(red, green, blue, 0.35F);
        consumer.addVertex(matrix, cx, cy, cz).setColor(red, green, blue, 0.35F);
        consumer.addVertex(matrix, dx, dy, dz).setColor(red, green, blue, 0.35F);
    }

    private static void edge(VertexConsumer consumer, Matrix4f matrix,
                             float red, float green, float blue,
                             float ax, float ay, float az, float bx, float by, float bz) {
        consumer.addVertex(matrix, ax, ay, az).setColor(red, green, blue, 1.0F);
        consumer.addVertex(matrix, bx, by, bz).setColor(red, green, blue, 1.0F);
    }

    @Nullable
    private BlockPos hoveredAt(GPStructureModel current, int mouseX, int mouseY) {
        if (!getBounds().contains(mouseX, mouseY)) {
            return null;
        }
        return pick(current, mouseX, mouseY);
    }

    /** 与渲染完全相同的矩阵，用于拾取。 */
    private Matrix4f transform(GPStructureModel current) {
        Vector3f centre = centre(current);
        return new Matrix4f()
                .translate(this.x + this.width / 2.0F + this.panX,
                        this.y + this.height / 2.0F + this.panY, 0.0F)
                .rotateX((float) Math.toRadians(this.pitch))
                .rotateY((float) Math.toRadians(this.yaw))
                .scale(scale(current), -scale(current), scale(current))
                .translate(-centre.x, -centre.y, -centre.z);
    }

    private Vector3f centre(GPStructureModel current) {
        return new Vector3f(current.width() / 2.0F, current.height() / 2.0F,
                current.depth() / 2.0F);
    }

    private float scale(GPStructureModel current) {
        float span = Math.max(current.width(), Math.max(current.height(), current.depth()));
        float fit = Math.min(this.width, this.height) / (span + 2.0F);
        return Mth.clamp(fit * this.zoom, MIN_SCALE, MAX_SCALE);
    }

    /** 场景内的点击：选中屏幕距离最近、且最靠前的那一格。 */
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !getBounds().contains(mouseX, mouseY) || this.model == null
                || Util.getMillis() < this.ignoreClicksUntil) {
            return false;
        }
        BlockPos best = pick(this.model, mouseX, mouseY);
        if (best == null) {
            return false;
        }
        this.selected = best;
        if (this.selectionListener != null) {
            this.selectionListener.accept(best, null);
        }
        return true;
    }

    /**
     * 正交拾取：鼠标点对应一条沿屏幕 z 的直线，和每格 AABB 求交后取 z 最大（最靠观察者）的命中。
     * 只比格心到鼠标的距离在正交视角下会选到后面的格子，尤其是最突出的那个角。
     */
    @Nullable
    private BlockPos pick(GPStructureModel current, int mouseX, int mouseY) {
        Matrix4f inverse = new Matrix4f(transform(current)).invert();
        Vector3f origin = inverse.transformPosition(new Vector3f(mouseX, mouseY, 0.0F));
        Vector3f direction = inverse.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));
        direction.normalize();

        BlockPos best = null;
        float bestDepth = Float.NEGATIVE_INFINITY;
        for (Cell cell : current.cells()) {
            float[] range = intersect(cell.pos(), origin, direction);
            if (range == null) {
                continue;
            }
            float depth;
            if (range[0] > 0.0F) {
                depth = range[0];
            } else depth = Math.min(range[1], 0.0F);
            if (depth > bestDepth) {
                bestDepth = depth;
                best = cell.pos();
            }
        }
        return best;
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

    /** 拖动：左键旋转（方向与指针相反），右键平移。 */
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (!getBounds().contains((int) mouseX, (int) mouseY)) {
            return false;
        }
        if (button == 1) {
            this.panX = Mth.clamp(this.panX + (float) dragX,
                    -this.width * 0.5F, this.width * 0.5F);
            this.panY = Mth.clamp(this.panY + (float) dragY,
                    -this.height * 0.5F, this.height * 0.5F);
            return true;
        }
        if (button != 0) {
            return false;
        }
        this.yaw += (float) dragX * 0.8F;
        this.pitch = Mth.clamp(this.pitch - (float) dragY * 0.8F, -80.0F, 80.0F);
        return true;
    }

    /** 滚轮缩放；返回 true 表示这次滚轮已被场景吃掉，EMI 不应换配方。 */
    public boolean mouseScrolled(int mouseX, int mouseY, double vertical) {
        if (vertical == 0.0 || !getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        this.zoom = Mth.clamp(this.zoom * (float) Math.pow(1.15, vertical), 0.4F, 2.0F);
        return true;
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
            for (Cell cell : model.cells()) {
                this.cells.put(cell.pos(), cell.state());
            }
        }

        @Override
        public @NotNull BlockState getBlockState(@NotNull BlockPos pos) {
            return this.cells.getOrDefault(pos, Blocks.AIR
                    .defaultBlockState());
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
