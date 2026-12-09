package net.fodoth.skina.goldenparadigm.mixin.tmrv;

import dev.nolij.toomanyrecipeviewers.plugin.Plugin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TMRV 的配方在「已经设过 plugin」时会直接抛裸 {@code IllegalStateException}，这条配方随后被当作
 * broken recipe 丢掉，EMI 里就看不到它。
 *
 * <p>同一条结构页/分类被多个入口注册时就会触发这个问题。把赋值改成幂等：已经设过就保留原归属、
 * 不再抛；归属只用于展示与去重，保留原值不会出错。</p>
 */
@Mixin(targets = "dev.nolij.toomanyrecipeviewers.impl.jei.api.recipe.RecipeManager$Category$Recipe",
        remap = false)
public abstract class TmrvRecipeSetPluginMixin {

    @Shadow
    private Plugin plugin;

    @Inject(method = "setPlugin", at = @At("HEAD"), cancellable = true)
    private void goldenparadigm$idempotentSetPlugin(Plugin incoming, CallbackInfo ci) {
        if (this.plugin != null) {
            ci.cancel();
        }
    }
}
