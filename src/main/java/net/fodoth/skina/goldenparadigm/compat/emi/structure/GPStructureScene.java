package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

/**
 * EMI 的结构预览组件。
 *
 * <p>相机、选中与输入留在这一层；绘制与拾取交给 EMI 与 JEI 共用的
 * {@link GPStructureSceneRenderer}。</p>
 */
public class GPStructureScene extends Widget {

    private final int x;
    private final int y;
    private final int width;
    private final int height;

    private final GPStructureSceneRenderer.Camera camera = new GPStructureSceneRenderer.Camera();

    @Nullable
    private GPStructureModel model;
    @Nullable
    private String title;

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
        this.camera.reset();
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

    public void clearSelection() {
        this.selected = null;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(this.x, this.y, this.width, this.height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        GPStructureSceneRenderer.render(graphics, this.x, this.y, this.width, this.height,
                this.model,
                this.title == null ? null : Component.translatable(this.title),
                this.camera, this.selected, mouseX, mouseY);
    }

    /** 场景内的点击：选中屏幕距离最近、且最靠前的那一格。 */
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !getBounds().contains(mouseX, mouseY) || this.model == null
                || Util.getMillis() < this.ignoreClicksUntil) {
            return false;
        }
        BlockPos best = GPStructureSceneRenderer.pick(this.model, this.x, this.y,
                this.width, this.height, this.camera, mouseX, mouseY);
        if (best == null) {
            return false;
        }
        this.selected = best;
        if (this.selectionListener != null) {
            this.selectionListener.accept(best, null);
        }
        return true;
    }

    /** 拖动：左键旋转（方向与指针相反），右键平移。 */
    public boolean mouseDragged(double mouseX, double mouseY, int button,
                                double dragX, double dragY) {
        if (!getBounds().contains((int) mouseX, (int) mouseY)) {
            return false;
        }
        if (button == 1) {
            this.camera.panX = Mth.clamp(this.camera.panX + (float) dragX,
                    -this.width * 0.5F, this.width * 0.5F);
            this.camera.panY = Mth.clamp(this.camera.panY + (float) dragY,
                    -this.height * 0.5F, this.height * 0.5F);
            return true;
        }
        if (button != 0) {
            return false;
        }
        this.camera.yaw += (float) dragX * 0.8F;
        this.camera.pitch = Mth.clamp(this.camera.pitch - (float) dragY * 0.8F,
                -80.0F, 80.0F);
        return true;
    }

    /** 滚轮缩放；返回 true 表示这次滚轮已被场景吃掉，EMI 不应换配方。 */
    public boolean mouseScrolled(int mouseX, int mouseY, double vertical) {
        if (vertical == 0.0 || !getBounds().contains(mouseX, mouseY)) {
            return false;
        }
        this.camera.zoom = Mth.clamp(
                this.camera.zoom * (float) Math.pow(1.15, vertical), 0.4F, 2.0F);
        return true;
    }
}
