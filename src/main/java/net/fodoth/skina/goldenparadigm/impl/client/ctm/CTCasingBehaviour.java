package net.fodoth.skina.goldenparadigm.impl.client.ctm;

import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 把机壳底板接到它所在的那面机壳墙上。
 *
 * <p>接缝两侧都会被问「你画的是哪种机壳」，所以墙能延伸进底板、也能延伸进另一台机器的底座，
 * 而两边都不需要知道对方是什么。任何不画机壳的东西——空气、拉杆、机器零件——都会终止这一段，
 * 这正是图纸边缘格存在的意义。</p>
 */
public final class CTCasingBehaviour extends AbstractCTBehaviour {

    public static final CTCasingBehaviour INSTANCE = new CTCasingBehaviour();

    private CTCasingBehaviour() {
    }

    /**
     * 这个面的图纸配对；该面不是机壳底板时返回 {@code null}。
     *
     * <p>配对按四边形实际携带的贴图来查，而不是按状态声明的机壳。一个只画一次的模型，无论被放成
     * 哪种机壳都可能画着默认机壳；若从状态出发建配对，条目的 original 永远对不上四边形，
     * 四边形就会被原样留下。</p>
     */
    @Override
    @Nullable
    public CTSpriteShift shift(BlockState state, Direction direction, @Nullable TextureAtlasSprite original) {
        if (original == null) {
            return null;
        }
        ResourceLocation drawn = original.contents().name();
        // 只有「纯机壳图」才重绘。上面画了图标、名字或箭头的面也是普通贴图，同样会走到这里，
        // 它们必须保留自己的美术，而不是被当成连接图纸采样。
        if (!CTCasingRegistry.isCasingSheet(drawn)) {
            return null;
        }
        Block casing = ICTConnectedBlock.casingOf(state);
        if (casing == null) {
            return null;
        }
        return CTCasingRegistry.shift(drawn, CTCasingRegistry.connectedSheetOf(casing));
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter level,
                              BlockPos pos, BlockPos otherPos, Direction face) {
        Block mine = ICTConnectedBlock.casingOf(state);
        return mine != null && mine == ICTConnectedBlock.casingOf(other);
    }

    @Override
    public ICTType dataType(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction) {
        return CTCasingRegistry.typeOf(ICTConnectedBlock.casingOf(state));
    }
}
