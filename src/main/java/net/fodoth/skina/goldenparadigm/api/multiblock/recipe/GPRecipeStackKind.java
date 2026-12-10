package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

/**
 * {@link GPRecipeStack} 的种类。
 *
 * <p>原先写作 {@code GPRecipeStackKind} 嵌套枚举，扁平化后独立成文件。序数就是线路格式，
 * 所以只在末尾追加，不重排。</p>
 */
public enum GPRecipeStackKind {
    ITEM,
    FLUID,
    CHEMICAL,
    /**
     * 神秘要素。
     *
     * <p>追加在末尾而非插入：序数由线路编解码器写出，重排会让旧版本客户端误读每一个条目。</p>
     */
    ESSENTIA,
    AE
}
