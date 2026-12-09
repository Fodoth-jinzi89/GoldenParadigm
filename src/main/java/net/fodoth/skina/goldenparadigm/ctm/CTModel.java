package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Re-points a model's casing faces at the right cell of a connected sheet.
 *
 * <p>The neighbour pattern is worked out once per block position and cached in the model data, which
 * the chunk renderer passes back in on every {@code getQuads} call — during meshing a face can be
 * asked for repeatedly, and walking eight neighbours each time would be paid again for the same
 * answer. Only the UVs change; geometry, tint and light are left alone.</p>
 */
public final class CTModel extends BakedModelWrapper<BakedModel> {

    private static final ModelProperty<FaceIndices> FACE_INDICES = new ModelProperty<>();

    private final ConnectedTextureBehaviour behaviour;

    public CTModel(BakedModel original, ConnectedTextureBehaviour behaviour) {
        super(original);
        this.behaviour = behaviour;
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData) {
        ModelData inherited = originalModel.getModelData(level, pos, state, modelData);
        return inherited.derive()
                .with(FACE_INDICES, indices(level, pos, state))
                .build();
    }

    private FaceIndices indices(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        FaceIndices faces = new FaceIndices();
        BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
        for (Direction face : Direction.values()) {
            // A face fully covered by a neighbour is not meshed, so its context is never needed.
            if (!Block.shouldRenderFace(state, level, pos, face, neighbour.setWithOffset(pos, face))) {
                continue;
            }
            CTType type = behaviour.dataType(level, pos, state, face);
            if (type == null) {
                continue;
            }
            CTContext context = behaviour.buildContext(level, pos, state, face, type.requirement());
            faces.put(face, type.textureIndex(context));
        }
        return faces;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                             @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = originalModel.getQuads(state, side, rand, data, renderType);
        if (state == null || !data.has(FACE_INDICES)) {
            return quads;
        }
        FaceIndices faces = data.get(FACE_INDICES);

        // Copied on the first remapped quad rather than up front: most models in the world are not
        // casings, and their lists must not be copied at all.
        List<BakedQuad> shifted = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            // Unculled quads, the ones returned for a null side, carry no direction and so have no
            // face to look a cell up by.
            Direction face = quad.getDirection();
            int index = 0;
            if (faces != null) {
                index = faces.get(face);
            }
            if (index < 0) {
                continue;
            }
            CTSpriteShift shift = behaviour.shift(state, face, quad.getSprite());
            if (shift == null || quad.getSprite() != shift.original()) {
                continue;
            }
            if (shifted == null) {
                shifted = new ArrayList<>(quads);
            }
            shifted.set(i, remap(quad, shift, index));
        }
        return shifted == null ? quads : shifted;
    }

    /**
     * Rewrites the four vertex UVs into one cell of the sheet.
     *
     * <p>A new quad is made because a baked model's arrays are shared: editing the vertices in place
     * would corrupt the model for every other position that uses it.</p>
     */
    private static BakedQuad remap(BakedQuad quad, CTSpriteShift shift, int index) {
        int[] vertices = Arrays.copyOf(quad.getVertices(), quad.getVertices().length);
        for (int vertex = 0; vertex < 4; vertex++) {
            int base = vertex * 8;
            float u = Float.intBitsToFloat(vertices[base + 4]);
            float v = Float.intBitsToFloat(vertices[base + 5]);
            vertices[base + 4] = Float.floatToRawIntBits(shift.targetU(u, index));
            vertices[base + 5] = Float.floatToRawIntBits(shift.targetV(v, index));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
    }

    /** One cell index per face, or {@code -1} for a face left as authored. */
    private static final class FaceIndices {

        private final int[] indices = new int[6];

        private FaceIndices() {
            Arrays.fill(indices, -1);
        }

        void put(Direction face, int index) {
            indices[face.get3DDataValue()] = index;
        }

        int get(Direction face) {
            return indices[face.get3DDataValue()];
        }
    }
}
