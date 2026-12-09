package net.fodoth.skina.goldenparadigm.compat.jade;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;

/** 两个 Mekanism mixin 共用的判断：Jade 看着的方块是不是通用总成。 */
public final class GPPortPanels {

    private GPPortPanels() {
    }

    public static boolean isAssembly(Accessor<?> accessor) {
        return accessor instanceof BlockAccessor block
                && block.getBlock() instanceof AbstractGPPortBlock port
                && port.kind() == GPPortKind.GENERAL;
    }
}
