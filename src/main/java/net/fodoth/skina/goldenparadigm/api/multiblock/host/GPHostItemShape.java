package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import java.util.List;

/**
 * 一个等级的作品清单。
 *
 * <p>用 record 把一组数字绑在一起：两个等级的机器不必在七个钩子上逐个回答“你问的是哪个等级”。</p>
 */
public record GPHostItemShape(int tier, int sizeX, int sizeY, int sizeZ, int controller,
                              int coils, int shells, int extra, List<GPHostItemPart> parts) {
}
