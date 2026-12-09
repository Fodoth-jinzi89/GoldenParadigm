package net.fodoth.skina.goldenparadigm.compat.jade;

import net.fodoth.skina.goldenparadigm.multiblock.machine.block.GPBasicChemicalReactorBlock;
import net.fodoth.skina.goldenparadigm.multiblock.port.block.GPPortBlock;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * 把主机与端口接进 Jade 的 tooltip。
 *
 * <p>Jade 靠注解发现插件，这个类只要存在并被标注即可。两半都需要：服务端送实时状态，
 * 客户端绘制；两者都挂在主机方块上。</p>
 *
 * <p>通用总成只注册客户端半边：它的内容本来就随方块实体更新到达客户端，再走一次服务端通道
 * 只会是同一批数字的第二份副本。</p>
 */
@WailaPlugin("goldenparadigm")
public final class GPJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(new GPReactorJadeProvider(),
                GPBasicChemicalReactorBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new GPReactorJadeComponent(),
                GPBasicChemicalReactorBlock.class);
        // 每个端口方块，而不只是总成：组件对其他种类不输出任何东西，且它们共用一个方块类。
        registration.registerBlockComponent(new GPGeneralJadeComponent(),
                GPPortBlock.class);
    }
}
