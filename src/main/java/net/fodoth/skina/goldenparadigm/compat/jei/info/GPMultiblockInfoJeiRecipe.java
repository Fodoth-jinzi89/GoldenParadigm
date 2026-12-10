package net.fodoth.skina.goldenparadigm.compat.jei.info;

import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 一台多方块机器的说明页：机器图标与名字，下面是自动换行的正文。
 *
 * <p>正文与 EMI 的说明页用同一套折行规则和同一份翻译键，因此两种查看器里的分页与行数一致。</p>
 */
public final class GPMultiblockInfoJeiRecipe {

    public static final int WIDTH = 180;
    public static final int HEADER = 24;
    public static final int LINE = 10;
    public static final int PADDING = 4;

    private final ResourceLocation id;
    private final RecipeType<GPMultiblockInfoJeiRecipe> type;
    private final ItemStack machine;
    private final String nameKey;
    private final List<FormattedCharSequence> lines;
    private final int height;

    public GPMultiblockInfoJeiRecipe(ResourceLocation id, ItemStack machine,
                                     String nameKey, String bodyKey) {
        this.id = id;
        // 每台机器一个分类：JEI 的催化剂是分类级的，只有拆开才能让 U 只翻出自己那一页。
        this.type = RecipeType.create(id.getNamespace(), id.getPath(),
                GPMultiblockInfoJeiRecipe.class);
        this.machine = machine;
        this.nameKey = nameKey;
        this.lines = wrap(Component.translatable(bodyKey));
        this.height = HEADER + PADDING + this.lines.size() * LINE + PADDING;
    }

    public ResourceLocation id() {
        return this.id;
    }

    public RecipeType<GPMultiblockInfoJeiRecipe> type() {
        return this.type;
    }

    public ItemStack machine() {
        return this.machine;
    }

    public String nameKey() {
        return this.nameKey;
    }

    public List<FormattedCharSequence> lines() {
        return this.lines;
    }

    public int height() {
        return this.height;
    }

    /** 与 EMI 的 {@code GPMultiblockInfoEmiRecipe.wrap} 相同。 */
    private static List<FormattedCharSequence> wrap(Component text) {
        Minecraft minecraft = Minecraft.getInstance();
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String paragraph : text.getString().split("\n", -1)) {
            if (paragraph.isBlank()) {
                lines.add(FormattedCharSequence.EMPTY);
                continue;
            }
            lines.addAll(minecraft.font.split(
                    Component.literal(paragraph).withStyle(text.getStyle()),
                    WIDTH - PADDING * 2));
        }
        return lines;
    }
}
