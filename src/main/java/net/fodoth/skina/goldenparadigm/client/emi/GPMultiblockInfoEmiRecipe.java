package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 一台多方块机器的说明页：机器图标与名字，下面是自动换行的正文。
 *
 * <p>只把机器本身登记为催化剂/产物，不登记输入：EMI 的 “uses” 会索引输入，如果把建材也写进去，
 * 对着任意机壳按 U 会翻出所有机器的页，而不是当前主机的页。</p>
 */
public final class GPMultiblockInfoEmiRecipe extends BasicEmiRecipe {

    private static final int WIDTH = 200;
    private static final int HEADER = 24;
    private static final int LINE = 10;
    private static final int PADDING = 4;
    private static final int BODY_COLOR = 0xFF000000;

    @Nullable
    private static EmiRecipeCategory category;

    private final EmiStack icon;
    private final String nameKey;
    private final List<FormattedCharSequence> lines;

    public GPMultiblockInfoEmiRecipe(ResourceLocation id, ItemStack machine, String nameKey,
                                     String bodyKey) {
        super(category(), id, WIDTH, HEADER + PADDING);
        this.icon = EmiStack.of(machine);
        this.nameKey = nameKey;
        this.lines = wrap(Component.translatable(bodyKey));

        this.catalysts = List.of(this.icon);
        this.outputs = List.of(this.icon);
        this.inputs = List.of();
        this.height = HEADER + PADDING + this.lines.size() * LINE + PADDING;
    }

    public static EmiRecipeCategory category() {
        if (category == null) {
            category = new EmiRecipeCategory(
                    ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "multiblock_info"),
                    new GPTextureEmiStack("textures/gui/multiblock_info.png",
                            "emi.category.goldenparadigm.multiblock_info"));
        }
        return category;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addSlot(this.icon, 2, 2);
        widgets.addText(Component.translatable(this.nameKey).withStyle(ChatFormatting.WHITE),
                24, 7, 0xFFFFFFFF, true);

        int y = HEADER + PADDING;
        for (FormattedCharSequence line : this.lines) {
            widgets.addText(line, PADDING, y, BODY_COLOR, false);
            y += LINE;
        }
    }

    private static List<FormattedCharSequence> wrap(Component text) {
        Minecraft minecraft = Minecraft.getInstance();
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (minecraft.font == null) {
            lines.add(text.getVisualOrderText());
            return lines;
        }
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
