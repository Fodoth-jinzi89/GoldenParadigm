package net.fodoth.skina.goldenparadigm.api.multiblock.host;

/**
 * 结构清单里的一行。
 *
 * @param minimum 最少数量；0 表示可以没有
 * @param nameKey 这一行的名称键
 */
public record GPHostItemPart(int minimum, String nameKey) {
}
