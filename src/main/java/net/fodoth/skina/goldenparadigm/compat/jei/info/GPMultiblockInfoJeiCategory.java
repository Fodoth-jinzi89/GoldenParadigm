package net.fodoth.skina.goldenparadigm.compat.jei.info;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;

/**
 * JEI 的多方块说明页，每台机器一个分类。
 *
 * <p>JEI 的工作站查找（U）是按分类返回的，把三页塞进同一个分类会让任意主机都翻出全部说明，
 * 所以这里一机一分类、一分类一页；分类标题带上机器名，图标也用机器本身。</p>
 *
 * <p>页面宽度与配方/结构页一致（180），并使用 JEI 的标准配方底板；正文在配方对象里按
 * 同样的宽度折行，页高因此各不相同。</p>
 */
public final class GPMultiblockInfoJeiCategory
        implements IRecipeCategory<GPMultiblockInfoJeiRecipe> {

    private static final int BODY_COLOUR = 0xFF000000;
    private static final int NAME_COLOUR = 0xFFFFFFFF;

    private final GPMultiblockInfoJeiRecipe recipe;
    private final IDrawable icon;

    public GPMultiblockInfoJeiCategory(IGuiHelper helper,
                                       GPMultiblockInfoJeiRecipe recipe) {
        this.recipe = recipe;
        this.icon = helper.createDrawableItemStack(recipe.machine());
    }

    @Override
    public @NotNull RecipeType<GPMultiblockInfoJeiRecipe> getRecipeType() {
        return this.recipe.type();
    }

    @Override
    public @NotNull Component getTitle() {
        return Component.translatable("jei.goldenparadigm.multiblock_info")
                .append(" - ")
                .append(Component.translatable(this.recipe.nameKey()));
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public int getWidth() {
        return GPMultiblockInfoJeiRecipe.WIDTH;
    }

    @Override
    public int getHeight() {
        return this.recipe.height();
    }

    @Override
    public void setRecipe(@NotNull IRecipeLayoutBuilder builder,
                          GPMultiblockInfoJeiRecipe recipe,
                          @NotNull IFocusGroup focuses) {
        // 机器图标是真正的槽位：悬停有 tooltip，R/U 也能从这一页跳走。
        builder.addOutputSlot(3, 3)
                .addItemStack(recipe.machine())
                .setStandardSlotBackground();
    }

    @Override
    public void createRecipeExtras(@NotNull IRecipeExtrasBuilder builder,
                                   GPMultiblockInfoJeiRecipe recipe,
                                   @NotNull IFocusGroup focuses) {
        builder.addWidget(new Text(recipe));
    }

    @Override
    public @NotNull ResourceLocation getRegistryName(GPMultiblockInfoJeiRecipe recipe) {
        return recipe.id();
    }

    /** 机器名与正文；坐标与 EMI 的说明页逐像素一致。 */
    private record Text(GPMultiblockInfoJeiRecipe recipe) implements IRecipeWidget {

        @Override
        public ScreenPosition getPosition() {
            return new ScreenPosition(0, 0);
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font,
                    Component.translatable(this.recipe.nameKey())
                            .withStyle(ChatFormatting.WHITE),
                    24, 7, NAME_COLOUR, true);

            int y = GPMultiblockInfoJeiRecipe.HEADER + GPMultiblockInfoJeiRecipe.PADDING;
            for (FormattedCharSequence line : this.recipe.lines()) {
                graphics.drawString(font, line,
                        GPMultiblockInfoJeiRecipe.PADDING, y, BODY_COLOUR, false);
                y += GPMultiblockInfoJeiRecipe.LINE;
            }
        }
    }
}
