package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * 表与版本号的不可变快照。
 *
 * <p>两者必须一起换：分开写的话，读者可能拿到新表配旧版本号（或反过来），
 * 主机就会漏掉一次重载。打包进一个 record 后，只剩一次 volatile 写。</p>
 *
 * <p>原先写作 {@code GPStructureSnapshot} 嵌套 record，扁平化后独立成文件；
 * 依旧是包内可见，不对外暴露。</p>
 */
record GPStructureSnapshot(Map<ResourceLocation, GPStructurePattern> layouts, int version) {
    static final GPStructureSnapshot EMPTY = new GPStructureSnapshot(Map.of(), 0);
}
