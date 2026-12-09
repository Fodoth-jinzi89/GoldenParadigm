package net.fodoth.skina.goldenparadigm.multiblock.block;

import net.fodoth.skina.goldenparadigm.ctm.CTConnectedBlock;
import net.fodoth.skina.goldenparadigm.ctm.CTTypes;
import net.minecraft.world.level.block.Block;

/**
 * A casing wall: the plain material a multiblock is built out of.
 *
 * <p>It has no behaviour of its own. Everything connected comes from implementing
 * {@link CTConnectedBlock} — the sheet is found by id ({@code shell_pp} draws
 * {@code shell_pp_ctm}), the layout is declared at registration, and neighbours are compared by
 * casing.</p>
 */
public class ShellBlock extends Block implements CTConnectedBlock {

    private final CTTypes layout;

    public ShellBlock(Properties properties, CTTypes layout) {
        super(properties);
        this.layout = layout;
    }

    @Override
    public CTTypes layout() {
        return layout;
    }
}
