package net.fodoth.skina.goldenparadigm.impl.common.novel;

import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBooks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 小说书物品。
 *
 * <p>物品本身不打开界面：右键由客户端的 {@code GPNovelClient} 接手，这样服务端不需要为了
 * 一次纯客户端阅读额外发包。物品只告诉客户端该读哪一本。</p>
 */
public class GPNovelBookItem extends Item {

    private final ResourceLocation novelId;

    public GPNovelBookItem(@NotNull ResourceLocation novelId, @NotNull Properties properties) {
        super(properties);
        this.novelId = novelId;
    }

    @NotNull
    public ResourceLocation novelId() {
        return novelId;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack,
                                @NotNull Item.TooltipContext context,
                                @NotNull List<Component> tooltip,
                                @NotNull TooltipFlag flag) {
        GPNovelBook book = GPNovelBooks.get(this.novelId);
        if (book != null) {
            tooltip.add(book.title().copy().withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.goldenparadigm.novel_book.open")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
