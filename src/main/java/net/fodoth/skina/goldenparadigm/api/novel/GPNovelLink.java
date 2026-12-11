package net.fodoth.skina.goldenparadigm.api.novel;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 目录页里的一条跳转。
 *
 * @param text       显示文字
 * @param targetPage 目标页在 {@code pages} 中的下标，从 0 开始
 * @param depth      嵌套层级，0 为顶层
 * @param children   子条目；没有时是空表
 */
public record GPNovelLink(@NotNull Component text, int targetPage, int depth,
                          @NotNull List<GPNovelLink> children) {

    public GPNovelLink {
        children = List.copyOf(children);
    }

    public boolean hasChildren() {
        return !children.isEmpty();
    }
}
