package net.fodoth.skina.goldenparadigm.mixin.jade;

import net.fodoth.skina.goldenparadigm.compat.jade.GPPortPanels;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import snownee.jade.api.Accessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * 阻止 Mekanism 自己的 Jade 面板画到通用总成上。
 *
 * <p>Mekanism 对着 {@code Block.class} 注册渲染器、对着 {@code BlockEntity.class} 注册数据源，
 * 所以每个回答化学品能力的方块都会多出一个面板。总成需要回答这个能力，否则漏斗够不到它，
 * 于是化学品列表就出现在我们自己的面板旁边。</p>
 */
@Mixin(value = mekanism.common.integration.lookingat.jade.JadeTooltipRenderer.class, remap = false)
public abstract class GeneralPortMekanismPanelMixin {

    @Inject(method = "appendTooltip", at = @At("HEAD"), cancellable = true, remap = false)
    private void goldenparadigm$skipGeneralTooltip(ITooltip tooltip, Accessor<?> accessor,
                                                   IPluginConfig config, CallbackInfo ci) {
        if (GPPortPanels.isAssembly(accessor)) {
            ci.cancel();
        }
    }
}
