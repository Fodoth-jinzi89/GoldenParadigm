package net.fodoth.skina.goldenparadigm.mixin.jade;

import net.fodoth.skina.goldenparadigm.compat.jade.GPPortPanels;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import snownee.jade.api.Accessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * 不再让 Jade 自己的物品/流体/能量面板画在通用总成上。
 *
 * <p>Jade 会给任何带物品栏、流体或能量能力的方块自动加面板，而总成正好注册了这些能力，供管道与
 * 主机访问。结果一个方块上出现好几块：我们自己的面板，然后是一份原始物品列表，再一份原始流体
 * 列表——后者还按格列出，看起来像重复。</p>
 *
 * <p>只取消 tooltip 不够：服务端半边会先收集内容再发过来，所以要连数据收集一起取消。</p>
 */
@Mixin(value = {
        snownee.jade.addon.universal.ItemStorageProvider.class,
        snownee.jade.addon.universal.FluidStorageProvider.class,
        snownee.jade.addon.universal.EnergyStorageProvider.class
}, remap = false)
public abstract class GeneralPortStoragePanelMixin {

    @Inject(method = "appendTooltip", at = @At("HEAD"), cancellable = true, remap = false)
    private void goldenparadigm$skipGeneralTooltip(ITooltip tooltip, Accessor<?> accessor,
                                                  IPluginConfig config, CallbackInfo ci) {
        if (GPPortPanels.isAssembly(accessor)) {
            ci.cancel();
        }
    }

    @Inject(method = "appendServerData", at = @At("HEAD"), cancellable = true, remap = false)
    private void goldenparadigm$skipGeneralData(CompoundTag tag, Accessor<?> accessor,
                                              CallbackInfo ci) {
        if (GPPortPanels.isAssembly(accessor)) {
            ci.cancel();
        }
    }
}
