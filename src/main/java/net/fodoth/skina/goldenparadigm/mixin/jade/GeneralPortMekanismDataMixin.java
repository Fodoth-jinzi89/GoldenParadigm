package net.fodoth.skina.goldenparadigm.mixin.jade;

import net.fodoth.skina.goldenparadigm.compat.jade.GPPortPanels;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import snownee.jade.api.Accessor;

/**
 * 阻止 Mekanism 为通用总成收集化学品列表。
 *
 * <p>绘制那一半由 {@link GeneralPortMekanismPanelMixin} 取消；这一半同样必要：
 * provider 跑在服务端并把内容发过去，不拦的话每次悬停都会收集并发送一份没人画的列表。</p>
 */
@Mixin(value = mekanism.common.integration.lookingat.jade.JadeDataProvider.class, remap = false)
public abstract class GeneralPortMekanismDataMixin {

    @Inject(method = "appendServerData*", at = @At("HEAD"), cancellable = true, remap = false)
    private void goldenparadigm$skipGeneralData(CompoundTag compoundTag, @Coerce Accessor<?> accessor, CallbackInfo ci) {
        if (GPPortPanels.isAssembly(accessor)) {
            ci.cancel();
        }
    }
}
