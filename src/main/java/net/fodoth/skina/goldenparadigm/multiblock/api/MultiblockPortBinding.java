package net.fodoth.skina.goldenparadigm.multiblock.api;

import net.minecraft.core.BlockPos;

/**
 * 成型结构里一个端口的位置与类型。
 *
 * <p>只保存主机需要知道的事实：位置、种类、方向与等级。具体存储仍然由端口自己的方块实体持有，
 * 主机通过 {@code level.getBlockEntity(pos)} 查询，不经过任何中间能力层。</p>
 */
public record MultiblockPortBinding(BlockPos pos, PortKind kind, PortMode mode, PortTier tier) {

    public boolean isInput() {
        return this.mode == PortMode.INPUT;
    }

    /** 能量输出仓（动力仓）不参与本机配方，只作为结构里的合法填充。 */
    public boolean isDynamo() {
        return this.kind == PortKind.ENERGY && this.mode == PortMode.OUTPUT;
    }
}
