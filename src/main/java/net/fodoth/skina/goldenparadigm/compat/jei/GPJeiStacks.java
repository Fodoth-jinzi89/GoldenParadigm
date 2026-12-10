package net.fodoth.skina.goldenparadigm.compat.jei;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.client.recipe_viewer.jei.MekanismJEI;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.IModIngredientRegistration;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortAmounts;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.compat.thaumcraft.GPAspectName;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.client.gui.AspectGuiRenderer;

import java.util.List;

/**
 * 把反应栈转成 JEI 的原料。
 *
 * <p>物品、流体与 Mekanism 化学品都有现成的 JEI ingredient，直接交给槽位；要素与 AE key
 * 没有，这里各自注册一个带数量的类型，并用端口窗口同一套画法补上图标与数量角标。</p>
 *
 * <p>可选模组的具名类型全部放在嵌套类里：外层只按 {@link ModList} 判断，缺席时那些类不会被加载，
 * 因此没有 Mekanism / Thaumcraft / AE2 的世界也能正常进游戏。</p>
 */
public final class GPJeiStacks {

    private static final String MEKANISM = "mekanism";
    private static final String THAUMCRAFT = "thaumcraft";
    private static final String AE2 = "ae2";

    /** 要素条目：标签 + 数量。 */
    public record EssentiaStack(String tag, long amount) {

        public static final Codec<EssentiaStack> CODEC = RecordCodecBuilder.create(
                instance -> instance.group(
                        Codec.STRING.fieldOf("tag").forGetter(EssentiaStack::tag),
                        Codec.LONG.fieldOf("amount").forGetter(EssentiaStack::amount)
                ).apply(instance, EssentiaStack::new));
    }

    public static final IIngredientType<EssentiaStack> ESSENTIA = () -> EssentiaStack.class;

    private static boolean essentiaRegistered;

    private GPJeiStacks() {
    }

    /** 注册本模组自己需要的 ingredient 类型；对应模组缺席时不注册。 */
    public static void register(IModIngredientRegistration registration) {
        if (ModList.get().isLoaded(THAUMCRAFT)) {
            registration.register(ESSENTIA, List.of(), new EssentiaHelper(),
                    Thaumcraft.renderer(), EssentiaStack.CODEC);
            essentiaRegistered = true;
        }
        if (ModList.get().isLoaded(AE2)) {
            Ae.register(registration);
        }
    }

    /**
     * 把一个反应栈放进槽位。
     *
     * <p>返回 {@code false} 表示这一格无法表示（模组缺失或 id 无效）。调用方仍然应当保留空槽，
     * 否则后面的条目会向前挤，与数据包的顺序对不上。</p>
     */
    public static boolean addTo(IRecipeSlotBuilder slot, GPRecipeStack stack,
                                @Nullable HolderLookup.Provider registries) {
        return switch (stack.kind()) {
            case ITEM -> addItem(slot, stack);
            case FLUID -> addFluid(slot, stack);
            case CHEMICAL -> ModList.get().isLoaded(MEKANISM)
                    && Chemical.add(slot, stack);
            case ESSENTIA -> essentiaRegistered && addEssentia(slot, stack);
            case AE -> ModList.get().isLoaded(AE2) && Ae.add(slot, stack, registries);
        };
    }

    /**
     * 概率条目的 tooltip。
     *
     * <p>EMI 侧也是同一句话，只是由 EMI 自己追加；JEI 没有概率概念，所以在这里手动补。</p>
     */
    public static void addChanceTooltip(IRecipeSlotBuilder slot, GPRecipeStack stack, boolean input) {
        if (stack.chance() >= 1.0D) {
            return;
        }
        String key = input
                ? "jei.goldenparadigm.chance.consume"
                : "jei.goldenparadigm.chance.produce";
        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                Component.translatable(key, percent(stack.chance()))
                        .withStyle(ChatFormatting.GOLD)));
    }

    /** 与 EMI 的 {@code EmiTooltip.chance} 相同的百分数写法。 */
    private static final java.text.DecimalFormat PERCENT =
            new java.text.DecimalFormat("0.##");

    private static String percent(double chance) {
        return PERCENT.format(chance * 100.0D);
    }

    private static boolean addItem(IRecipeSlotBuilder slot, GPRecipeStack stack) {
        ItemStack item = stack.toItemStack();
        if (item.isEmpty()) {
            return false;
        }
        slot.addItemStack(item);
        return true;
    }

    private static boolean addFluid(IRecipeSlotBuilder slot, GPRecipeStack stack) {
        FluidStack fluid = stack.toFluidStack();
        if (fluid.isEmpty()) {
            return false;
        }
        slot.addFluidStack(fluid.getFluid(), fluid.getAmount());
        // 与 EMI 一样只画满格图标；不按 1000 mB 的比例画半格。
        slot.setFluidRenderer(Math.max(1L, fluid.getAmount()), false, 16, 16);
        return true;
    }

    private static boolean addEssentia(IRecipeSlotBuilder slot, GPRecipeStack stack) {
        String tag = stack.essentiaTag();
        if (tag == null || tag.isBlank()) {
            return false;
        }
        slot.addIngredient(ESSENTIA, new EssentiaStack(tag, stack.amount()));
        return true;
    }

    /** 右下角数量，画法与 {@code GPStackCell.drawAmount} 一致。 */
    private static void drawAmount(GuiGraphics graphics, long amount, boolean counted,
                                   int x, int y) {
        Font font = Minecraft.getInstance().font;
        Component text = Component.literal(GPPortAmounts.number(amount, counted));
        int width = font.width(text);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 200.0F);
        graphics.drawString(font, text, x + 17 - width, y + 9, 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    private static final class EssentiaHelper implements IIngredientHelper<EssentiaStack> {

        @Override
        public @NotNull IIngredientType<EssentiaStack> getIngredientType() {
            return ESSENTIA;
        }

        @Override
        public @NotNull String getDisplayName(EssentiaStack stack) {
            Component name = GPAspectName.of(stack.tag());
            return name != null ? name.getString() : stack.tag();
        }

        @Override
        public @NotNull Object getUid(@NotNull EssentiaStack stack, @NotNull UidContext context) {
            return uid(stack);
        }

        /**
         * 19.76 的 {@code IIngredientHelper} 仍把旧方法声明为抽象，实现类无法不覆写；
         * 新代码走 {@link #getUid}，这里只做兼容转发。
         */
        @Override
        @SuppressWarnings("removal")
        public @NotNull String getUniqueId(@NotNull EssentiaStack stack, @NotNull UidContext context) {
            return uid(stack);
        }

        private static String uid(EssentiaStack stack) {
            return "thaumcraft:essentia/" + stack.tag();
        }

        @Override
        public @NotNull ResourceLocation getResourceLocation(EssentiaStack stack) {
            return ResourceLocation.fromNamespaceAndPath("thaumcraft", stack.tag());
        }

        @Override
        public @NotNull EssentiaStack copyIngredient(@NotNull EssentiaStack stack) {
            return stack;
        }

        @Override
        public long getAmount(EssentiaStack stack) {
            return stack.amount();
        }

        @Override
        public @NotNull EssentiaStack copyWithAmount(EssentiaStack stack, long amount) {
            return new EssentiaStack(stack.tag(), amount);
        }

        @Override
        public @NotNull String getErrorInfo(EssentiaStack stack) {
            if (stack != null) {
                return "essentia " + stack.tag();
            }
            return "";
        }

        @Override
        public boolean isValidIngredient(EssentiaStack stack) {
            return stack.tag() != null && !stack.tag().isBlank();
        }
    }

    /**
     * Thaumcraft 的绘制入口。
     *
     * <p>单独一层，保证没有 Thaumcraft 时不会去解析它的类。</p>
     */
    private static final class Thaumcraft {

        private static IIngredientRenderer<EssentiaStack> renderer() {
            return new EssentiaRenderer();
        }

        private static final class EssentiaRenderer
                implements IIngredientRenderer<EssentiaStack> {

            @Override
            public void render(@NotNull GuiGraphics graphics, @NotNull EssentiaStack stack,
                               int posX, int posY,
                               @NotNull IIngredientRenderContext context) {
                draw(graphics, stack, posX, posY);
            }

            /** 旧接口的抽象方法，19.76 仍要求存在，只做转发。 */
            @Override
            @SuppressWarnings("removal")
            public void render(@NotNull GuiGraphics graphics, @NotNull EssentiaStack stack) {
                draw(graphics, stack, 0, 0);
            }

            private static void draw(GuiGraphics graphics, EssentiaStack stack,
                                     int x, int y) {
                try {
                    var aspect = Aspect.getAspect(stack.tag());
                    if (aspect != null) {
                        AspectGuiRenderer.draw(graphics, aspect, x, y, 16, 1.0F);
                    }
                } catch (LinkageError | RuntimeException unavailable) {
                    return;
                }
                if (stack.amount() > 1) {
                    drawAmount(graphics, stack.amount(), true, x, y);
                }
            }

            @Override
            public void getTooltip(@NotNull ITooltipBuilder tooltip, @NotNull EssentiaStack stack,
                                   @NotNull Item.TooltipContext context,
                                   @Nullable Player player,
                                   @NotNull TooltipFlag flag) {
                tooltip.addAll(tooltip(stack));
            }

            @Override
            @SuppressWarnings("removal")
            public @NotNull List<Component> getTooltip(@NotNull EssentiaStack stack,
                                                       @NotNull TooltipFlag flag) {
                return tooltip(stack);
            }

            private static List<Component> tooltip(EssentiaStack stack) {
                Component name = GPAspectName.of(stack.tag());
                return List.of(name != null ? name : Component.literal(stack.tag()));
            }
        }
    }

    /** Mekanism 化学品。类型与 helper 由 Mekanism 自己的 JEI 插件注册。 */
    private static final class Chemical {

        private static boolean add(IRecipeSlotBuilder slot, GPRecipeStack stack) {
            var holder = MekanismAPI.CHEMICAL_REGISTRY.getHolder(stack.id()).orElse(null);
            if (holder == null) {
                return false;
            }
            slot.addIngredient(MekanismJEI.TYPE_CHEMICAL,
                    new ChemicalStack(holder, stack.amount()));
            return true;
        }
    }

    /**
     * AE2 的 key。
     *
     * <p>AE2 19.2 没有 JEI 支持，只能自己注册。图标与 tooltip 都走 AE 自己的渲染器，
     * 和终端里看到的一致。</p>
     */
    private static final class Ae {

        private static final IIngredientType<AeStack> TYPE = () -> AeStack.class;

        public record AeStack(AEKey key, long amount) {

            public static final Codec<AeStack> CODEC = RecordCodecBuilder.create(
                    instance -> instance.group(
                            AEKey.CODEC.fieldOf("key").forGetter(AeStack::key),
                            Codec.LONG.fieldOf("amount").forGetter(AeStack::amount)
                    ).apply(instance, AeStack::new));
        }

        private static void register(IModIngredientRegistration registration) {
            registration.register(TYPE, List.of(), new Helper(), new Renderer(),
                    AeStack.CODEC);
        }

        private static boolean add(IRecipeSlotBuilder slot, GPRecipeStack stack,
                                   @Nullable HolderLookup.Provider registries) {
            if (registries == null) {
                return false;
            }
            CompoundTag tag = stack.tag();
            if (tag == null) {
                return false;
            }
            AEKey key = AEKey.fromTagGeneric(registries, tag);
            if (key == null) {
                return false;
            }
            slot.addIngredient(TYPE, new AeStack(key, stack.amount()));
            return true;
        }

        private static final class Helper implements IIngredientHelper<AeStack> {

            @Override
            public @NotNull IIngredientType<AeStack> getIngredientType() {
                return TYPE;
            }

            @Override
            public @NotNull String getDisplayName(AeStack stack) {
                return AEKeyRendering.getDisplayName(stack.key()).getString();
            }

            @Override
            public @NotNull Object getUid(@NotNull AeStack stack, @NotNull UidContext context) {
                return uid(stack);
            }

            /** 同要素条目：旧方法是 19.76 的抽象方法，只做兼容转发。 */
            @Override
            @SuppressWarnings("removal")
            public @NotNull String getUniqueId(@NotNull AeStack stack, @NotNull UidContext context) {
                return uid(stack);
            }

            private static String uid(AeStack stack) {
                return stack.key().getType().getId() + "/" + stack.key().getId();
            }

            @Override
            public @NotNull ResourceLocation getResourceLocation(AeStack stack) {
                return stack.key().getId();
            }

            @Override
            public @NotNull AeStack copyIngredient(@NotNull AeStack stack) {
                return stack;
            }

            @Override
            public long getAmount(AeStack stack) {
                return stack.amount();
            }

            @Override
            public @NotNull AeStack copyWithAmount(AeStack stack, long amount) {
                return new AeStack(stack.key(), amount);
            }

            @Override
            public @NotNull String getErrorInfo(AeStack stack) {
                if (stack != null) {
                    return "AE key " + stack.key();
                }
                return "";
            }

            @Override
            public boolean isValidIngredient(AeStack stack) {
                return stack.key() != null;
            }
        }

        private static final class Renderer implements IIngredientRenderer<AeStack> {

            @Override
            public void render(@NotNull GuiGraphics graphics, @NotNull AeStack stack,
                               int posX, int posY,
                               @NotNull IIngredientRenderContext context) {
                draw(graphics, stack, posX, posY);
            }

            /** 旧接口的抽象方法，19.76 仍要求存在，只做转发。 */
            @Override
            @SuppressWarnings("removal")
            public void render(@NotNull GuiGraphics graphics, @NotNull AeStack stack) {
                draw(graphics, stack, 0, 0);
            }

            private static void draw(GuiGraphics graphics, AeStack stack, int x, int y) {
                try {
                    AEKeyRendering.drawInGui(
                            Minecraft.getInstance(), graphics, x, y, stack.key());
                } catch (LinkageError | RuntimeException unavailable) {
                    return;
                }
                if (stack.amount() > 1) {
                    drawAmount(graphics, stack.amount(), false, x, y);
                }
            }

            @Override
            public void getTooltip(@NotNull ITooltipBuilder tooltip, @NotNull AeStack stack,
                                   @NotNull Item.TooltipContext context,
                                   @Nullable Player player,
                                   @NotNull TooltipFlag flag) {
                tooltip.addAll(tooltip(stack));
            }

            @Override
            @SuppressWarnings("removal")
            public @NotNull List<Component> getTooltip(@NotNull AeStack stack,
                                                       @NotNull TooltipFlag flag) {
                return tooltip(stack);
            }

            private static List<Component> tooltip(AeStack stack) {
                return AEKeyRendering.getTooltip(stack.key());
            }
        }
    }
}
