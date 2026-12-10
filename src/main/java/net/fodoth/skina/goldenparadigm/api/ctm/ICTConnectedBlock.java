package net.fodoth.skina.goldenparadigm.api.ctm;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 由「绘制连接美术」的方块实现。
 *
 * <p>实现它就等于完成注册：模型包装、贴图集解析、邻居判定都会从注册表里发现这个方块。
 * 实现者必须提供 {@code block/<id>.png} 与 {@code block/<id>_ctm.png} 两张图。</p>
 */
public interface ICTConnectedBlock {

    /**
     * 这个状态绘制的机壳，可能是另一个方块。
     *
     * <p>可以换成任意机壳的端口，回答的是它当前装着的机壳，于是底板会跟着那面墙走。
     * 本身就是机壳的方块用默认实现即可。</p>
     */
    default Block casing(BlockState state) {
        return (Block) this;
    }

    /** {@code _ctm} 图纸的打包布局。 */
    default ICTType layout() {
        return CTTypes.RECTANGLE;
    }

    /** 某个状态绘制的机壳；方块不画机壳时返回 {@code null}。 */
    static Block casingOf(BlockState state) {
        return state.getBlock() instanceof ICTConnectedBlock connected ? connected.casing(state) : null;
    }
}
