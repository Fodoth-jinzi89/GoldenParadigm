package net.fodoth.skina.goldenparadigm.impl.common.novel;

import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBooks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 小说书物品。
 *
 * <p>所有书共用同一个物品 id，具体读取哪一本由 stack 上的 {@code NovelId} 自定义数据决定；
 * {@code custom_model_data} 只负责切换物品图标。物品本身不打开界面：右键由客户端的
 * {@code GPNovelClient} 接手，这样服务端不需要为了纯客户端阅读额外发包。</p>
 */
public class GPNovelBookItem extends Item {

    private static final String NOVEL_ID_TAG = "NovelId";

    public GPNovelBookItem(@NotNull Properties properties) {
        super(properties);
    }

    @Nullable
    public static ResourceLocation getNovelId(@NotNull ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(NOVEL_ID_TAG)) {
            return null;
        }
        return ResourceLocation.tryParse(data.copyTag().getString(NOVEL_ID_TAG));
    }

    public static void setNovelId(@NotNull ItemStack stack, @NotNull ResourceLocation novelId,
                                  int modelData) {
        CompoundTag tag = new CompoundTag();
        tag.putString(NOVEL_ID_TAG, novelId.toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (modelData > 0) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(modelData));
        }
    }

    public static ItemStack create(@NotNull Item item, @NotNull ResourceLocation novelId,
                                   int modelData) {
        ItemStack stack = new ItemStack(item);
        setNovelId(stack, novelId, modelData);
        return stack;
    }

    @Override
    @NotNull
    public Component getName(@NotNull ItemStack stack) {
        ResourceLocation novelId = getNovelId(stack);
        GPNovelBook book = novelId == null ? null : GPNovelBooks.get(novelId);
        if (book == null) {
            return super.getName(stack);
        }
        return Component.literal("《").append(book.title()).append(Component.literal("》"));
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack,
                                @NotNull Item.TooltipContext context,
                                @NotNull List<Component> tooltip,
                                @NotNull TooltipFlag flag) {
        ResourceLocation novelId = getNovelId(stack);
        GPNovelBook book = novelId == null ? null : GPNovelBooks.get(novelId);
        if (book != null && !book.author().getString().isBlank()) {
            tooltip.add(Component.translatable("tooltip.goldenparadigm.novel_book.author",
                    book.author()).withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("tooltip.goldenparadigm.novel_book.open")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
