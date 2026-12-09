package net.fodoth.skina.goldenparadigm.multiblock.api;

/** 端口方块实体对外暴露的身份，供结构扫描建立绑定。 */
public interface MultiblockPort {

    PortKind portKind();

    PortMode portMode();

    PortTier portTier();
}
