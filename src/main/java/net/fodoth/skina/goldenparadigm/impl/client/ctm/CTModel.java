package net.fodoth.skina.goldenparadigm.impl.client.ctm;

import net.fodoth.skina.goldenparadigm.api.ctm.CTContext;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTType;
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
 * 把模型上的机壳面重新指向连接图纸里正确的格子。
 *
 * <p>邻居形态按方块坐标算一次，缓存在模型数据里，区块渲染器每次调 {@code getQuads} 都会把它带回来
 * ——构建网格时同一个面可能被反复索取，每次都走一遍八个邻居等于为同一个答案重复付费。这里只改 UV，
 * 几何、着色与光照一概不动。</p>
 */
public final class CTModel extends BakedModelWrapper<BakedModel> {

    private static final ModelProperty<FaceIndices> FACE_INDICES = new ModelProperty<>();

    private final AbstractCTBehaviour behaviour;

    public CTModel(BakedModel original, AbstractCTBehaviour behaviour) {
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
            // 被邻居完全盖住的面不会参与构建网格，它的上下文自然也用不上。
            if (!Block.shouldRenderFace(state, level, pos, face, neighbour.setWithOffset(pos, face))) {
                continue;
            }
            ICTType type = behaviour.dataType(level, pos, state, face);
            if (type == null) {
                continue;
            }
            CTContext context = behaviour.buildContext(level, pos, state, face, type.requirement());
            faces.put(face, type.textureIndex(context));
        }
        return faces;
    }

    @SuppressWarnings({"ConstantValue", "DataFlowIssue"})
    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand,
                                             @NotNull ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = originalModel.getQuads(state, side, rand, data, renderType);
        if (state == null || !data.has(FACE_INDICES)) {
            return quads;
        }
        FaceIndices faces = data.get(FACE_INDICES);

        // 第一个需要重映射的四边形出现时才复制：世界里的绝大多数模型都不是机壳，
        // 它们的列表连复制都不该付。
        List<BakedQuad> shifted = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            // 随 side 为 null 一起返回的通用四边形没有朝向，没有面可以拿来查格子。
            Direction face = quad.getDirection();
            if (face == null) {
                continue;
            }
            int index = faces.get(face);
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
     * 把四个顶点的 UV 改写进图纸的一格。
     *
     * <p>必须新建四边形：烘焙模型的顶点数组是共用的，就地改会把所有用到这个模型的坐标一起改坏。</p>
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

    /** 每个面一个格号；保持原样的面为 {@code -1}。 */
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
