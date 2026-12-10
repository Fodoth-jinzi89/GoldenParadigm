package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

/**
 * 一次补壳的结果。
 *
 * <p>原先写作 {@code GPStructureBuildResult} 嵌套 record，扁平化后独立成文件。</p>
 *
 * @param placed  实际补进世界的机壳格数
 * @param missing 背包里料不够、没能补上的机壳格数
 */
public record GPStructureBuildResult(int placed, int missing) {
}
