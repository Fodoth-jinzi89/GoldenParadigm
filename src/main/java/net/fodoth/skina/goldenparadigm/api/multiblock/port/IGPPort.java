package net.fodoth.skina.goldenparadigm.api.multiblock.port;

/** 端口方块实体对外暴露的身份，供结构扫描建立绑定。 */
public interface IGPPort {

    GPPortKind portKind();

    GPPortMode portMode();

    GPPortTier portTier();
}
