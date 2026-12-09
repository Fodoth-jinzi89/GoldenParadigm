package net.fodoth.skina.goldenparadigm.compat.jade;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.emi.emi.api.stack.EmiIngredient;
import net.fodoth.skina.goldenparadigm.compat.emi.GPEmiStacks;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec2;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.ui.Element;

/**
 * 在 Jade tooltip 里画一个 EMI 原料。
 *
 * <p>化学品与要素都没有 Jade 能自己搭的图标，但 EMI 里都有现成的渲染：化学品画自己的贴图，
 * 要素在有 scex 时也能画。复用那个栈，tooltip 与配方页看到的才是同一张图。</p>
 */
public final class GPEmiJadeElement extends Element {

    private static final float SIZE = 16.0F;

    private final EmiIngredient ingredient;
    private final float scale;

    public GPEmiJadeElement(EmiIngredient ingredient, float scale) {
        this.ingredient = ingredient;
        this.scale = scale;
    }

    public static @Nullable GPEmiJadeElement of(GPRecipeStack stack, float scale) {
        if (!ModList.get().isLoaded("emi")) {
            return null;
        }
        var level = Minecraft.getInstance().level;
        var ingredient = GPEmiStacks.toEmiIngredient(
                stack, level == null ? null : level.registryAccess());
        return ingredient == null ? null : new GPEmiJadeElement(ingredient, scale);
    }

    @Override
    public Vec2 getSize() {
        return new Vec2(SIZE * this.scale, SIZE * this.scale);
    }

    @Override
    public void render(GuiGraphics graphics, float x, float y, float mouseX, float mouseY) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(this.scale, this.scale, 1.0F);
        this.ingredient.render(graphics, 0, 0, 0.0F);
        pose.popPose();
    }
}
