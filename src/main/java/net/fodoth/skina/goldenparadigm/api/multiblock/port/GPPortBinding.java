package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.core.BlockPos;

/**
 * 成型结构里一个端口的位置与类型。
 *
 * <p>只保存主机需要知道的事实：位置、种类、方向与等级。具体存储仍然由端口自己的方块实体持有，
 * 主机通过 {@code level.getBlockEntity(pos)} 查询，不经过任何中间能力层。</p>
 */
public record GPPortBinding(BlockPos pos, GPPortKind kind, GPPortMode mode, GPPortTier tier) {

    public boolean isInput() {
        return this.mode == GPPortMode.INPUT;
    }

    /** 能量输出仓（动力仓）不参与本机配方，只作为结构里的合法填充。 */
    public boolean isDynamo() {
        return this.kind == GPPortKind.ENERGY && this.mode == GPPortMode.OUTPUT;
    }
}
