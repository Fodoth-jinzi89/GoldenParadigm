package net.fodoth.skina.goldenparadigm.impl.client.ctm;

import net.fodoth.skina.goldenparadigm.api.ctm.ICTType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * 一份解析好的配对：模型实际画的那张贴图、它应该改用的连接图纸，以及图纸的打包布局。
 *
 * <p>一个面的四个顶点 UV 一起重映射，所以朝向不变，只是采样的格子变了。偏移量在贴图自己的
 * 0..1 空间里计算，因此与分辨率无关：16px 和 32px 的材质包都会落到正确的格子上。</p>
 */
public record CTSpriteShift(TextureAtlasSprite original, TextureAtlasSprite target, ICTType type) {

    /**
     * 把一个面的 U 映射到第 {@code index} 格。
     */
    public float targetU(float u, int index) {
        int size = type.sheetSize();
        int column = index % size;
        return target.getU((original.getUOffset(u) + column) / (float) size);
    }

    /**
     * 把一个面的 V 映射到第 {@code index} 格。
     */
    public float targetV(float v, int index) {
        int size = type.sheetSize();
        // 这里必须用整数除法：要的是行号，不是「占整张图纸的几分之几」。
        int row = index / size;
        return target.getV((original.getVOffset(v) + row) / (float) size);
    }
}
