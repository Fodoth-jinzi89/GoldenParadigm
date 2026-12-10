package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

/**
 * 我们自己坐标系里的主机格：列自西向东、层自底向上、行自北向南。
 *
 * <p>原先写作 {@code GPStructureMaster} 嵌套 record，扁平化后独立成文件。</p>
 */
public record GPStructureMaster(int column, int layer, int row) {
}
