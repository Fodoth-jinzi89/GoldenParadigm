package net.fodoth.skina.goldenparadigm.impl.common.shell.block;

import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.ctm.CTTypes;
import net.minecraft.world.level.block.Block;

/**
 * 机壳墙：多方块搭建用的基础材质。
 *
 * <p>它本身没有任何行为。与「连接」有关的一切都来自实现 {@link ICTConnectedBlock}——
 * 图纸按 id 查找（{@code shell_pp} 画 {@code shell_pp_ctm}），布局在注册时声明，
 * 邻居之间按机壳比较。</p>
 */
public class GPShellBlock extends Block implements ICTConnectedBlock {

    private final CTTypes layout;

    public GPShellBlock(Properties properties, CTTypes layout) {
        super(properties);
        this.layout = layout;
    }

    @Override
    public CTTypes layout() {
        return layout;
    }
}
