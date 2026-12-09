package net.fodoth.skina.goldenparadigm.mixin.emi;

import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.screen.RecipeScreen;
import dev.emi.emi.screen.WidgetGroup;
import net.fodoth.skina.goldenparadigm.client.emi.GPReactionPagedGrid;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureCandidateColumn;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureEmiRecipe;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureResetButton;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureScene;
import net.fodoth.skina.goldenparadigm.client.structure.GPStructureTierSlider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 把滚轮与拖动送给本模组的分页网格。
 *
 * <p>EMI 只向配方组件转发 {@code mouseClicked} 与 {@code keyPressed}，基类没有滚轮或拖动钩子，
 * 自己翻页的组件永远收不到这两个事件。{@code RecipeScreen.mouseScrolled} 本来会把滚轮当成
 * 「下一条配方」，指针在网格上时这样正好是错的。</p>
 */
@Mixin(value = RecipeScreen.class, remap = false, priority = 500)
public abstract class GPReactionScrollMixin {

    /** 小数滚轮累计，只有整页时才翻。 */
    @Unique
    private static double gp$scrollAccumulator;

    @Shadow
    private List<WidgetGroup> currentPage;

    /** 把屏幕坐标换算到组件组自己的坐标空间。 */
    @Unique
    private static double[] gp$toWidgetSpace(WidgetGroup group, double mouseX, double mouseY,
                                             int logicalWidth, int logicalHeight) {
        int onScreenWidth = group.getWidth();
        int onScreenHeight = group.getHeight();
        double scaleX = onScreenWidth > 0 ? onScreenWidth / (double) logicalWidth : 1.0;
        double scaleY = onScreenHeight > 0 ? onScreenHeight / (double) logicalHeight : 1.0;
        return new double[]{
                (mouseX - group.x()) / scaleX,
                (mouseY - group.y()) / scaleY
        };
    }

    @Unique
    private static GPReactionPagedGrid gp$gridAt(WidgetGroup group, double mouseX, double mouseY) {
        double localX = mouseX - group.x();
        double localY = mouseY - group.y();

        for (Widget widget : group.widgets) {
            if (widget instanceof GPReactionPagedGrid grid
                    && grid.getBounds().contains((int) localX, (int) localY)) {
                return grid;
            }
        }
        return null;
    }

    @Unique
    private static boolean gp$isStructurePage(WidgetGroup group) {
        for (Widget widget : group.widgets) {
            if (widget instanceof GPStructureScene) {
                return true;
            }
        }
        return false;
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void gp$scrollReactionGrids(double mouseX, double mouseY, double horizontalAmount,
                                        double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (verticalAmount == 0.0 || this.currentPage == null) {
            return;
        }

        for (WidgetGroup group : this.currentPage) {
            double[] structural = gp$toWidgetSpace(group, mouseX, mouseY,
                    GPStructureEmiRecipe.WIDTH, GPStructureEmiRecipe.HEIGHT);
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureCandidateColumn column
                        && column.mouseScrolled((int) structural[0], (int) structural[1],
                        verticalAmount)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureTierSlider slider
                        && slider.mouseScrolled((int) structural[0], (int) structural[1],
                        verticalAmount)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureScene scene
                        && scene.mouseScrolled((int) structural[0], (int) structural[1],
                        verticalAmount)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            GPReactionPagedGrid grid = gp$gridAt(group, mouseX, mouseY);
            if (grid == null) {
                if (gp$isStructurePage(group)
                        && structural[0] >= 0 && structural[1] >= 0
                        && structural[0] < GPStructureEmiRecipe.WIDTH
                        && structural[1] < GPStructureEmiRecipe.HEIGHT) {
                    cir.setReturnValue(true);
                    return;
                }
                continue;
            }

            gp$scrollAccumulator += verticalAmount;
            int pages = (int) gp$scrollAccumulator;
            gp$scrollAccumulator -= pages;
            if (pages != 0) {
                grid.scrollRows(-pages);
            }

            // 即使还不够一整页也吃掉事件，否则 EMI 会在指针底下换配方。
            cir.setReturnValue(true);
            return;
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void gp$clickStructureWidgets(double mouseX, double mouseY, int button,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (this.currentPage == null) {
            return;
        }
        for (WidgetGroup group : this.currentPage) {
            double[] local = gp$toWidgetSpace(group, mouseX, mouseY,
                    GPStructureEmiRecipe.WIDTH, GPStructureEmiRecipe.HEIGHT);
            int localX = (int) local[0];
            int localY = (int) local[1];
            // 候选栏按注册顺序排在场景之后（它要盖在场景上），但点击必须先问它：
            // 二级列表展开时压着场景，点它的物品不能穿透成一次场景拾取。
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureCandidateColumn column
                        && column.mouseClicked(localX, localY, button)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureResetButton reset
                        && reset.mouseClicked(localX, localY, button)) {
                    cir.setReturnValue(true);
                    return;
                }
                if (widget instanceof GPStructureScene scene
                        && scene.mouseClicked(localX, localY, button)) {
                    cir.setReturnValue(true);
                    return;
                }
                if (widget instanceof GPStructureTierSlider slider
                        && slider.pickAt(localX, localY)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void gp$dragReactionScrollbar(double mouseX, double mouseY, int button,
                                          double dragX, double dragY,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (this.currentPage == null) {
            return;
        }

        for (WidgetGroup group : this.currentPage) {
            double[] structural = gp$toWidgetSpace(group, mouseX, mouseY,
                    GPStructureEmiRecipe.WIDTH, GPStructureEmiRecipe.HEIGHT);
            double localX = structural[0];
            double localY = structural[1];
            for (Widget widget : group.widgets) {
                if (widget instanceof GPStructureScene scene
                        && scene.mouseDragged(localX, localY, button, dragX, dragY)) {
                    cir.setReturnValue(true);
                    return;
                }
                if (widget instanceof GPStructureTierSlider slider
                        && slider.pickAt((int) localX, (int) localY)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
            GPReactionPagedGrid grid = gp$gridAt(group, mouseX, mouseY);
            if (grid == null) {
                continue;
            }
            if (grid.scrollTo(mouseX - group.x(), mouseY - group.y())) {
                cir.setReturnValue(true);
                return;
            }
        }
    }
}
