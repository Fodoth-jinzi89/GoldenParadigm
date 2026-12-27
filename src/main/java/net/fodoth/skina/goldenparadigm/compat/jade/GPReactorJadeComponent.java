package net.fodoth.skina.goldenparadigm.compat.jade;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

import mekanism.api.MekanismAPI;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.GPEmiStacks;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStatus;
import net.fodoth.skina.goldenparadigm.compat.thaumcraft.GPAspectName;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.api.ui.ProgressStyle;

import java.util.ArrayList;
import java.util.List;

/**
 * 反应釜的 Jade 面板。
 *
 * <p>每一行都只在机器确实有话说时出现：频道与进度条只在合成时存在，能量条只在接了能量仓时出现。
 * 空闲、没供电的机器因此只占一行，而不是一墙的零。</p>
 */
public final class GPReactorJadeComponent implements IBlockComponentProvider {

    private static final int BAR_TRACK = 0xFF555555;
    private static final int PROGRESS_FILL = 0xFFD8B33A;
    private static final int ENERGY_FILL = 0xFFB03030;
    /**
     * 纯白。
     *
     * <p>不能写 {@code 0xFFFFFFFF}：Jade 把 {@code -1} 当作「未设置」，会换成主题的中灰色。
     * 差一步的白色肉眼无差别，却会被当作真实颜色使用。</p>
     */
    private static final int BAR_TEXT = 0xFFFFFFFE;

    private static final int MAX_PRODUCTS = 6;

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                "chemical_reactor_body");
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        CompoundTag root = accessor.getServerData().getCompound(GPReactorJadeProvider.ROOT);
        if (root.isEmpty()) {
            return;
        }

        GPHostStatus status = statusOf(root);
        boolean running = status == GPHostStatus.PROCESSING;

        int structureTier = root.getInt(GPReactorJadeProvider.STRUCTURE_TIER);
        if (structureTier > 0) {
            tooltip.add(Component.translatable("gui.goldenparadigm.jade.structure_tier.label")
                    .withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(String.valueOf(structureTier))
                            .withStyle(ChatFormatting.AQUA)));
        }

        tooltip.add(statusLine(root, status));

        Component switches = switchSummary(root.getInt(GPReactorJadeProvider.FLAGS));
        if (switches != null) {
            tooltip.add(switches);
        }

        if (running && root.getBoolean(GPReactorJadeProvider.HAS_CHANNEL)) {
            tooltip.add(Component.translatable("gui.goldenparadigm.jade.channel",
                    root.getInt(GPReactorJadeProvider.CHANNEL)).withStyle(ChatFormatting.GRAY));
        }

        int energyTier = root.getInt(GPReactorJadeProvider.ENERGY_TIER);
        if (energyTier > 0) {
            GPPortTier tier = GPPortTier.byLevel(energyTier);
            tooltip.add(Component.translatable("gui.goldenparadigm.jade.energy_tier.label")
                    .withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(tier.code())
                            .withStyle(Style.EMPTY.withColor(tier.colour()))));
        }

        long power = root.getLong(GPReactorJadeProvider.POWER);
        if (power > 0L) {
            tooltip.add(figureLine("gui.goldenparadigm.jade.power", power));
        }

        int rate = root.getInt(GPReactorJadeProvider.RATE);
        if (rate > 0) {
            tooltip.add(figureLine("gui.goldenparadigm.jade.max_input", rate));
        }

        boolean generatorFuel = root.contains(GPReactorJadeProvider.FUEL);
        Component progressLabel = generatorFuel
                ? fuelLabel(root) : (running ? progressLabel(root) : null);
        int capacity = root.getInt(GPReactorJadeProvider.CAPACITY);
        Component energyLabel = capacity > 0 ? energyLabel(root, capacity) : null;

        int width = sharedWidth(progressLabel, energyLabel);
        if (progressLabel != null) {
            Component label = pad(progressLabel, width);
            tooltip.add(generatorFuel ? fuelBar(root, label) : progressBar(root, label));
        }
        if (energyLabel != null) {
            tooltip.add(energyBar(root, capacity, pad(energyLabel, width)));
        }

        if (running) {
            appendProducts(tooltip, root);
        }
    }

    private static Component figureLine(String labelKey, long value) {
        return Component.translatable(labelKey).withStyle(ChatFormatting.GREEN)
                .append(Component.literal(GPEnergyFormat.formatWithUnit(value, "FE/t"))
                        .withStyle(ChatFormatting.AQUA));
    }

    private static GPHostStatus statusOf(CompoundTag root) {
        try {
            return GPHostStatus.valueOf(root.getString(GPReactorJadeProvider.STATUS));
        } catch (IllegalArgumentException unknown) {
            return GPHostStatus.OTHER;
        }
    }

    private static Component statusLine(CompoundTag root, GPHostStatus status) {
        String key = switch (status) {
            case IDLE -> "gui.goldenparadigm.chemical_reactor.status.idle";
            case PROCESSING -> "gui.goldenparadigm.chemical_reactor.status.processing";
            case OFF -> "gui.goldenparadigm.chemical_reactor.status.off";
            case NO_ENERGY -> "gui.goldenparadigm.chemical_reactor.status.no_energy";
            case BROKEN_STRUCTURE -> "gui.goldenparadigm.chemical_reactor.status.broken_structure";
            case STARTING, OTHER -> "gui.goldenparadigm.chemical_reactor.status.other";
            case PAUSED -> "gui.goldenparadigm.chemical_reactor.status.paused";
            case INSUFFICIENT_ENERGY_HATCH ->
                    "gui.goldenparadigm.chemical_reactor.status.insufficient_energy_hatch";
        };
        if (status == GPHostStatus.PROCESSING) {
            return Component.translatable("gui.goldenparadigm.jade.status.processing")
                    .withStyle(ChatFormatting.GREEN);
        }
        if (status == GPHostStatus.INSUFFICIENT_ENERGY_HATCH) {
            return Component.translatable(key,
                            GPEnergyFormat.formatExpanded(
                                    root.getInt(GPReactorJadeProvider.REFUSED_COST)))
                    .withStyle(ChatFormatting.RED);
        }
        return Component.translatable(key).withStyle(switch (status) {
            case IDLE -> ChatFormatting.YELLOW;
            case PAUSED -> ChatFormatting.YELLOW;
            //noinspection DataFlowIssue
            case OFF, NO_ENERGY, BROKEN_STRUCTURE, OTHER, INSUFFICIENT_ENERGY_HATCH ->
                    ChatFormatting.RED;
            default -> ChatFormatting.WHITE;
        });
    }

    @Nullable
    private static Component switchSummary(int flags) {
        List<Component> lit = new ArrayList<>();
        if ((flags & GPMultiblockMenu.FLAG_LOCK_RECIPE) != 0) {
            lit.add(Component.translatable("gui.goldenparadigm.chemical_reactor.lock.short"));
        }
        if ((flags & GPMultiblockMenu.FLAG_VOID_OUTPUT) != 0) {
            lit.add(Component.translatable("gui.goldenparadigm.chemical_reactor.void.short"));
        }
        if ((flags & GPMultiblockMenu.FLAG_BATCH_MODE) != 0) {
            lit.add(Component.translatable("gui.goldenparadigm.chemical_reactor.batch.short"));
        }
        if ((flags & GPMultiblockMenu.FLAG_ISOLATE_INPUT) != 0) {
            lit.add(Component.translatable("gui.goldenparadigm.chemical_reactor.isolate.short"));
        }
        if (lit.isEmpty()) {
            return null;
        }

        MutableComponent joined = Component.empty();
        for (int index = 0; index < lit.size(); index++) {
            if (index > 0) {
                joined.append(" ");
            }
            joined.append(lit.get(index));
        }
        return joined.withStyle(ChatFormatting.YELLOW);
    }

    private static Component progressLabel(CompoundTag root) {
        int progress = root.getInt(GPReactorJadeProvider.PROGRESS);
        int length = root.getInt(GPReactorJadeProvider.LENGTH);
        return Component.translatable("gui.goldenparadigm.jade.progress",
                GPDurationFormat.format(progress), GPDurationFormat.format(length));
    }

    private static IElement progressBar(CompoundTag root, Component label) {
        int progress = root.getInt(GPReactorJadeProvider.PROGRESS);
        int length = root.getInt(GPReactorJadeProvider.LENGTH);
        float fraction = length <= 0 ? 0.0F
                : Math.clamp(progress / (float) length, 0.0F, 1.0F);
        return bar(fraction, label, PROGRESS_FILL);
    }

    private static Component fuelLabel(CompoundTag root) {
        long fuel = root.getLong(GPReactorJadeProvider.FUEL);
        return Component.translatable("gui.goldenparadigm.coal_generator.fuel_buffer",
                GPEnergyFormat.formatExpandedWithUnit(fuel, "FE"));
    }

    private static IElement fuelBar(CompoundTag root, Component label) {
        long fuel = root.getLong(GPReactorJadeProvider.FUEL);
        long total = root.getLong(GPReactorJadeProvider.FUEL_MAX);
        float fraction = total <= 0L ? 0.0F
                : Math.clamp(fuel / (float) total, 0.0F, 1.0F);
        return bar(fraction, label, PROGRESS_FILL);
    }

    private static Component energyLabel(CompoundTag root, int capacity) {
        int stored = root.getInt(GPReactorJadeProvider.ENERGY);
        return Component.translatable("gui.goldenparadigm.jade.energy",
                GPEnergyFormat.formatWithUnit(stored, "FE"),
                GPEnergyFormat.formatWithUnit(capacity, "FE"));
    }

    private static IElement energyBar(CompoundTag root, int capacity, Component label) {
        int stored = root.getInt(GPReactorJadeProvider.ENERGY);
        float fraction = Math.clamp(stored / (float) capacity, 0.0F, 1.0F);
        return bar(fraction, label, ENERGY_FILL);
    }

    private static IElement bar(float fraction, Component label, int fill) {
        ProgressStyle style = IElementHelper.get().progressStyle()
                .color(BAR_TRACK, fill)
                .textColor(BAR_TEXT)
                .fitContentX(false);
        return IElementHelper.get().progress(fraction, label, style,
                BoxStyle.getNestedBox(), false);
    }

    private static final int SOLO_BAR_TEXT_WIDTH = 96;

    private static int sharedWidth(@Nullable Component progress, @Nullable Component energy) {
        if (progress == null || energy == null) {
            return SOLO_BAR_TEXT_WIDTH;
        }
        return Math.max(font().width(progress), font().width(energy));
    }

    private static Component pad(Component label, int width) {
        int current = font().width(label);
        if (current >= width) {
            return label;
        }
        int spaces = (width - current) / 4;
        if (spaces <= 0) {
            return label;
        }
        return Component.empty().append(label).append(" ".repeat(spaces));
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private static void appendProducts(ITooltip tooltip, CompoundTag root) {
        ListTag products = root.getList(GPReactorJadeProvider.PRODUCTS, Tag.TAG_COMPOUND);
        if (products.isEmpty()) {
            return;
        }

        tooltip.add(Component.translatable("gui.goldenparadigm.jade.expected")
                .withStyle(ChatFormatting.GRAY));

        int shown = 0;
        for (int index = 0; index < products.size() && shown < MAX_PRODUCTS; index++) {
            CompoundTag entry = products.getCompound(index);
            IElement icon = iconOf(entry);
            if (icon == null) {
                continue;
            }
            List<IElement> row = new ArrayList<>(3);
            row.add(icon);
            row.add(IElementHelper.get().spacer(2, 0));
            row.add(IElementHelper.get().text(productLabel(entry)));
            tooltip.add(row);
            shown++;
        }

        int remaining = products.size() - shown;
        if (remaining > 0) {
            tooltip.add(Component.translatable("gui.goldenparadigm.jade.more", remaining)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Nullable
    private static IElement iconOf(CompoundTag entry) {
        String kind = entry.getString(GPReactorJadeProvider.PRODUCT_KIND);
        ResourceLocation id = ResourceLocation.tryParse(
                entry.getString(GPReactorJadeProvider.PRODUCT_ID));
        if (id == null) {
            return null;
        }
        if (GPReactorJadeProvider.KIND_FLUID.equals(kind)) {
            var fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(null);
            if (fluid == null) {
                return null;
            }
            return IElementHelper.get().fluid(JadeFluidObject.of(fluid, 1L));
        }
        if (GPReactorJadeProvider.KIND_NAMED.equals(kind)) {
            return emiIconOf(entry, id);
        }
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) {
            return null;
        }
        return IElementHelper.get().item(new ItemStack(item, 1));
    }

    private static Component productLabel(CompoundTag entry) {
        String kind = entry.getString(GPReactorJadeProvider.PRODUCT_KIND);
        ResourceLocation id = ResourceLocation.tryParse(
                entry.getString(GPReactorJadeProvider.PRODUCT_ID));
        long amount = entry.getLong(GPReactorJadeProvider.PRODUCT_COUNT);
        String size = GPEnergyFormat.formatExpanded(amount);

        Component name = nameOf(entry, kind, id);
        if (name == null) {
            name = Component.literal(id == null ? "?" : id.getPath());
        }
        if (GPReactorJadeProvider.KIND_FLUID.equals(kind)) {
            return Component.literal("").append(name).append(" " + size + " mB");
        }
        if (GPReactorJadeProvider.KIND_NAMED.equals(kind)) {
            GPRecipeStackKind real = realKindOf(entry);
            if (real == GPRecipeStackKind.CHEMICAL) {
                return Component.literal("").append(name).append(" " + size + " mB");
            }
            return Component.literal("").append(name).append(" " + size);
        }
        return Component.literal("").append(name).append(" × " + size);
    }

    @Nullable
    private static Component nameOf(CompoundTag entry, String kind, @Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        if (GPReactorJadeProvider.KIND_FLUID.equals(kind)) {
            var fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(null);
            return fluid == null ? null : fluid.getFluidType().getDescription();
        }
        if (!GPReactorJadeProvider.KIND_NAMED.equals(kind)) {
            var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            return item == null ? null : new ItemStack(item).getHoverName();
        }
        GPRecipeStackKind real = realKindOf(entry);
        if (real == GPRecipeStackKind.CHEMICAL) {
            try {
                var holder = MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).orElse(null);
                if (holder != null) {
                    return holder.value().getTextComponent();
                }
            } catch (NoClassDefFoundError | RuntimeException absent) {
                // 没装 Mekanism，或这个 id 不是本整合包的化学品。
            }
            return Component.literal(id.getPath());
        }
        String tag = id.getPath();
        try {
            var aspect = GPAspectName.of(tag);
            return aspect == null ? Component.literal(tag) : aspect;
        } catch (NoClassDefFoundError absent) {
            return Component.literal(tag);
        }
    }

    @Nullable
    private static IElement emiIconOf(CompoundTag entry, ResourceLocation id) {
        if (!ModList.get().isLoaded("emi")) {
            return null;
        }
        GPRecipeStackKind kind = realKindOf(entry);
        GPRecipeStack stack = new GPRecipeStack(kind, id, 1L, null);
        var level = Minecraft.getInstance().level;
        var ingredient = GPEmiStacks
                .toEmiIngredient(stack, level == null ? null : level.registryAccess());
        return ingredient == null ? null : new GPEmiJadeElement(ingredient, 1.0F);
    }

    private static GPRecipeStackKind realKindOf(CompoundTag entry) {
        String name = entry.getString(GPReactorJadeProvider.PRODUCT_REAL_KIND);
        for (GPRecipeStackKind kind : GPRecipeStackKind.values()) {
            if (kind.name().equals(name)) {
                return kind;
            }
        }
        return GPRecipeStackKind.CHEMICAL;
    }
}
