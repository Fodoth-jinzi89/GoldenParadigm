package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Implemented by a block that draws connected art.
 *
 * <p>Implementing this is the whole registration: the model wrapper, the atlas resolution and the
 * neighbour test all discover the block from the registry. A block that implements it must ship
 * {@code block/<id>.png} and {@code block/<id>_ctm.png}.</p>
 */
public interface CTConnectedBlock {

    /**
     * The casing this state draws, which may be another block.
     *
     * <p>A port that can be re-skinned into any casing answers with the casing it currently holds, so
     * its plate follows that casing's wall. Blocks that are the casing themselves keep the default.</p>
     */
    default Block casing(BlockState state) {
        return (Block) this;
    }

    /** The layout the {@code _ctm} sheet is packed in. */
    default CTTypes layout() {
        return CTTypes.RECTANGLE;
    }

    /** The casing a state draws, or {@code null} when its block draws none. */
    static Block casingOf(BlockState state) {
        return state.getBlock() instanceof CTConnectedBlock connected ? connected.casing(state) : null;
    }
}
