package net.fodoth.skina.goldenparadigm.api.novel;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 小说书的一页。
 *
 * <p>页面按 JSON 里的顺序一对一对开显示：下标 0 是左页，1 是右页，2 是下一张的左页。
 * 所以献词、目录这类前置页要把它们的页数算进翻页位置。</p>
 */
@SuppressWarnings("ALL")
public sealed interface GPNovelPage
        permits GPNovelPage.Dedicate, GPNovelPage.Contents, GPNovelPage.Chapter, GPNovelPage.Text {

    /** 献词页：一张插画、一句献词和一段说明文字。 */
    record Dedicate(@Nullable ResourceLocation image, @NotNull Component dedication,
                    @NotNull Component text) implements GPNovelPage {

        public Dedicate {
            dedication = dedication == null ? Component.empty() : dedication;
            text = text == null ? Component.empty() : text;
        }
    }

    /** 目录页：标题加若干可点击的跳转。 */
    record Contents(@NotNull Component title, @NotNull List<GPNovelLink> links)
            implements GPNovelPage {

        public Contents {
            title = title == null ? Component.empty() : title;
            links = List.copyOf(links);
        }
    }

    /** 章节页：章节标题、分隔线和正文。 */
    record Chapter(@NotNull Component title, @NotNull Component text) implements GPNovelPage {

        public Chapter {
            title = title == null ? Component.empty() : title;
            text = text == null ? Component.empty() : text;
        }
    }

    /** 普通正文页。 */
    record Text(@NotNull Component text) implements GPNovelPage {

        public Text {
            text = text == null ? Component.empty() : text;
        }
    }
}
