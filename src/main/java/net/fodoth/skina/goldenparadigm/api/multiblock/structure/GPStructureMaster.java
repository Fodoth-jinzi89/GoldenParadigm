package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

/**
 * 我们自己坐标系里的主机格：列自西向东、层自底向上、行自北向南。
 */
public record GPStructureMaster(int column, int layer, int row) {
}
