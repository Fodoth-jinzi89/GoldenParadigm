package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Connects casing plates to the casing wall they sit in.
 *
 * <p>Both sides of a seam are asked which casing they draw, so a wall continues into a plate and into
 * another machine's base without either side knowing what the other is. Anything that draws no casing
 * — air, a lever, a machine part — ends the run, which is exactly what the sheet's edge cells are
 * for.</p>
 */
public final class CTCasingBehaviour extends ConnectedTextureBehaviour {

    public static final CTCasingBehaviour INSTANCE = new CTCasingBehaviour();

    private CTCasingBehaviour() {
    }

    /**
     * The sheet pairing for a face, or {@code null} when this face is not a casing plate.
     *
     * <p>The entry is keyed on the sprite the quad actually carries, not on the state's casing. A model
     * authored once may draw a default casing whatever casing it is placed as; starting from the state
     * would build a pairing whose original never matches the quad, and the quad would go unchanged.</p>
     */
    @Override
    @Nullable
    public CTSpriteShift shift(BlockState state, Direction direction, @Nullable TextureAtlasSprite original) {
        if (original == null) {
            return null;
        }
        ResourceLocation drawn = original.contents().name();
        // Only a plain casing sheet is re-skinned. A face with an icon, a name or an arrow drawn on top
        // is its own texture, ends up here too, and must keep its art rather than be sampled out of a
        // connected sheet.
        if (!CTCasingRegistry.isCasingSheet(drawn)) {
            return null;
        }
        Block casing = CTConnectedBlock.casingOf(state);
        if (casing == null) {
            return null;
        }
        return CTCasingRegistry.shift(drawn, CTCasingRegistry.connectedSheetOf(casing));
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter level,
                              BlockPos pos, BlockPos otherPos, Direction face) {
        Block mine = CTConnectedBlock.casingOf(state);
        return mine != null && mine == CTConnectedBlock.casingOf(other);
    }

    @Override
    public CTType dataType(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction) {
        return CTCasingRegistry.typeOf(CTConnectedBlock.casingOf(state));
    }
}
