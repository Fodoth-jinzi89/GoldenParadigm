package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.stack.EmiStack;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 分类图标用贴图而不是物品：信息页的图标是美术资源，没有对应物品。
 * 32×32 的图整体缩进 16×16 的分类方格。
 */
public final class GPTextureEmiStack extends EmiStack {

    private final ResourceLocation texture;
    private final String nameKey;

    public GPTextureEmiStack(String path, String nameKey) {
        this.texture = ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, path);
        this.nameKey = nameKey;
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
        graphics.blit(this.texture, x, y, 16, 16, 0.0F, 0.0F, 32, 32, 32, 32);
    }

    @Override
    public EmiStack copy() {
        return new GPTextureEmiStack(this.texture.getPath(), this.nameKey);
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public @NotNull DataComponentPatch getComponentChanges() {
        return DataComponentPatch.EMPTY;
    }

    @Override
    public @NotNull ResourceLocation getId() {
        return this.texture;
    }

    @Override
    public @NotNull Object getKey() {
        return this.texture.toString();
    }

    @Override
    public @NotNull Component getName() {
        return Component.translatable(this.nameKey);
    }

    @Override
    public @NotNull List<Component> getTooltipText() {
        return List.of(getName());
    }
}
