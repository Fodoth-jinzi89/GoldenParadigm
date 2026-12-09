package net.fodoth.skina.goldenparadigm.compat.jade;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlockEntity;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortGeneralStorage;
import net.fodoth.skina.goldenparadigm.multiblock.port.compat.GPAspectNames;
import net.fodoth.skina.goldenparadigm.util.GPEnergyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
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
 * 通用总成的 Jade 面板：这一仓现在装了什么。
 *
 * <p>直接从客户端的方块实体读，而不是再走一次网络：总成本来就会把内容随方块实体更新推给附近客户端，
 * 窗口读的就是那一份。再问服务端一次只会成为第三份副本，还可能和另外两份对不上。</p>
 */
public final class GPGeneralJadeComponent implements IBlockComponentProvider {

    /** 每类最多画几条，多出来的折成一行灰字。 */
    private static final int MAX_PER_KIND = 4;

    private static final int BAR_TRACK = 0xFF555555;
    private static final int ENERGY_FILL = 0xFFB03030;
    /** 纯白；原因同 {@link GPReactorJadeComponent}。 */
    private static final int BAR_TEXT = 0xFFFFFFFE;

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "general_assembly");
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof GPPortBlockEntity port)
                || port.kind() != PortKind.GENERAL) {
            return;
        }
        GPPortGeneralStorage assembly = port.generalStorage();
        if (assembly == null) {
            return;
        }

        IElement energy = energyBar(assembly);
        if (energy != null) {
            tooltip.add(energy);
        }

        tooltip.add(Component.translatable("gui.goldenparadigm.jade.general.capacity",
                        GPEnergyFormat.format(assembly.bytesUsed()),
                        GPEnergyFormat.format(assembly.byteBudget()),
                        assembly.typesUsed(),
                        assembly.typeBudget())
                .withStyle(ChatFormatting.GREEN));

        appendKind(tooltip, "gui.goldenparadigm.port.kind.item", itemRows(assembly));
        appendKind(tooltip, "gui.goldenparadigm.port.kind.fluid", fluidRows(assembly));

        if (ModList.get().isLoaded("mekanism")) {
            appendKind(tooltip, "gui.goldenparadigm.port.kind.chemical", chemicalRows(assembly));
        }
        if (ModList.get().isLoaded("thaumcraft")) {
            appendKind(tooltip, "gui.goldenparadigm.port.kind.essentia", essentiaRows(assembly));
        }
    }

    @Nullable
    private static IElement energyBar(GPPortGeneralStorage assembly) {
        int stored = assembly.energy().getEnergyStored();
        int capacity = assembly.energy().getMaxEnergyStored();
        if (stored <= 0 || capacity <= 0) {
            return null;
        }
        float fraction = Math.max(0.0F, Math.min(1.0F, stored / (float) capacity));
        Component label = Component.translatable("gui.goldenparadigm.jade.energy",
                GPEnergyFormat.formatWithUnit(stored, "FE"),
                GPEnergyFormat.formatWithUnit(capacity, "FE"));
        ProgressStyle style = IElementHelper.get().progressStyle()
                .color(BAR_TRACK, ENERGY_FILL)
                .textColor(BAR_TEXT)
                .fitContentX(false);
        return IElementHelper.get().progress(fraction, label, style,
                BoxStyle.getNestedBox(), false);
    }

    private static void appendKind(ITooltip tooltip, String headingKey, List<List<IElement>> rows) {
        if (rows.isEmpty()) {
            return;
        }
        tooltip.add(Component.translatable(headingKey).withStyle(ChatFormatting.GRAY));
        int shown = Math.min(rows.size(), MAX_PER_KIND);
        for (int index = 0; index < shown; index++) {
            tooltip.add(rows.get(index));
        }
        if (rows.size() > shown) {
            tooltip.add(Component.translatable("gui.goldenparadigm.jade.more", rows.size() - shown)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static List<List<IElement>> itemRows(GPPortGeneralStorage assembly) {
        // 同一个物品可能占多格，Jade 里合成一行显示总量，否则「2 格 4 铁 + 1 格 4 铁」看起来像两条独立记录。
        List<ItemStack> merged = new ArrayList<>();
        var handler = assembly.items();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack existing = null;
            for (ItemStack candidate : merged) {
                if (ItemStack.isSameItemSameComponents(candidate, stack)) {
                    existing = candidate;
                    break;
                }
            }
            if (existing == null) {
                merged.add(stack.copyWithCount(stack.getCount()));
            } else {
                existing.setCount(existing.getCount() + stack.getCount());
            }
        }
        List<List<IElement>> rows = new ArrayList<>();
        for (ItemStack stack : merged) {
            rows.add(line(
                    IElementHelper.get().item(stack.copyWithCount(1)),
                    stack.getHoverName(), stack.getCount(), ""));
        }
        return rows;
    }

    private static List<List<IElement>> fluidRows(GPPortGeneralStorage assembly) {
        // 流体同样按 mB 合并：总成的一格只有几百 mB，一条 1000 mB 的配方必然跨格。
        List<FluidStack> merged = new ArrayList<>();
        var handler = assembly.fluids();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            var stack = handler.getFluidInTank(tank);
            if (stack.isEmpty()) {
                continue;
            }
            FluidStack existing = null;
            for (FluidStack candidate : merged) {
                if (FluidStack.isSameFluidSameComponents(candidate, stack)) {
                    existing = candidate;
                    break;
                }
            }
            if (existing == null) {
                merged.add(stack.copy());
            } else {
                existing.setAmount(existing.getAmount() + stack.getAmount());
            }
        }
        List<List<IElement>> rows = new ArrayList<>();
        for (FluidStack stack : merged) {
            rows.add(line(
                    IElementHelper.get().fluid(JadeFluidObject.of(stack.getFluid(), 1L)),
                    stack.getHoverName(), stack.getAmount(), " mB"));
        }
        return rows;
    }

    private static List<List<IElement>> chemicalRows(GPPortGeneralStorage assembly) {
        List<List<IElement>> rows = new ArrayList<>();
        for (var stack : mergeById(assembly.chemicalContents())) {
            rows.add(line(GPEmiJadeElement.of(stack, 1.0F),
                    chemicalName(stack.id()), stack.amount(), ""));
        }
        return rows;
    }

    private static List<List<IElement>> essentiaRows(GPPortGeneralStorage assembly) {
        List<List<IElement>> rows = new ArrayList<>();
        for (var stack : mergeById(assembly.essentiaContents())) {
            rows.add(line(GPEmiJadeElement.of(stack, 1.0F),
                    aspectName(stack.id()), stack.amount(), ""));
        }
        return rows;
    }

    /** 化学品/要素按 id 合并，跨格的数量算在一起。 */
    private static List<net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack> mergeById(
            List<net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack> stacks) {
        List<net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack> merged =
                new ArrayList<>();
        for (var stack : stacks) {
            int existing = -1;
            for (int index = 0; index < merged.size(); index++) {
                if (merged.get(index).id().equals(stack.id())) {
                    existing = index;
                    break;
                }
            }
            if (existing < 0) {
                merged.add(stack);
            } else {
                var before = merged.get(existing);
                merged.set(existing, new net.fodoth.skina.goldenparadigm.multiblock.recipe
                        .GPReactionStack(before.kind(), before.id(),
                        before.amount() + stack.amount(), before.tag(), before.chance()));
            }
        }
        return merged;
    }

    private static Component chemicalName(ResourceLocation id) {
        try {
            var holder = mekanism.api.MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).orElse(null);
            if (holder != null) {
                return holder.value().getTextComponent();
            }
        } catch (NoClassDefFoundError | RuntimeException absent) {
            // 没装 Mekanism，或这个 id 不是本整合包的化学品。
        }
        return Component.literal(id.getPath());
    }

    private static Component aspectName(ResourceLocation id) {
        try {
            var aspect = GPAspectNames.of(id.getPath());
            return aspect == null ? Component.literal(id.getPath()) : aspect;
        } catch (NoClassDefFoundError absent) {
            return Component.literal(id.getPath());
        }
    }

    private static List<IElement> line(IElement icon, Component name, long amount, String unit) {
        List<IElement> row = new ArrayList<>(3);
        if (icon != null) {
            row.add(icon);
            row.add(IElementHelper.get().spacer(2, 0));
        }
        row.add(IElementHelper.get().text(Component.literal("")
                .append(name.copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" × " + GPEnergyFormat.formatExpanded(amount) + unit)
                        .withStyle(ChatFormatting.AQUA))));
        return row;
    }
}
