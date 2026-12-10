package net.fodoth.skina.goldenparadigm.api.ctm;

import net.minecraft.resources.ResourceLocation;

/**
 * 连接图纸的排布方式，以及某个邻居形态该取哪一格。
 *
 * <p>一张图纸是 {@link #sheetSize()} × {@link #sheetSize()} 的方格，每格正好是一张完整的方块
 * 贴图。{@link #textureIndex} 给出一个扁平格号；打包方式是各布局自己的事，
 * {@code OMNIDIRECTIONAL} 就用算术把 47 个有效格塞进 8×8 的图纸，而不是规整排成一行行。</p>
 */
public interface ICTType {

    ResourceLocation id();

    int sheetSize();

    CTContextRequirement requirement();

    int textureIndex(CTContext context);
}
