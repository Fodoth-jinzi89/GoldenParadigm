package net.fodoth.skina.goldenparadigm.compat.jade;

import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.port.block.GPPortBlock;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;

/** 两个 Mekanism mixin 共用的判断：Jade 看着的方块是不是通用总成。 */
public final class GPPortPanels {

    private GPPortPanels() {
    }

    public static boolean isAssembly(Accessor<?> accessor) {
        return accessor instanceof BlockAccessor block
                && block.getBlock() instanceof GPPortBlock port
                && port.kind() == PortKind.GENERAL;
    }
}
