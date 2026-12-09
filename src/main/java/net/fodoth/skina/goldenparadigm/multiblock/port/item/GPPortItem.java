package net.fodoth.skina.goldenparadigm.multiblock.port.item;

import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;

import net.fodoth.skina.goldenparadigm.multiblock.api.PortEnergyTiers;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.port.block.GPPortBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import net.fodoth.skina.goldenparadigm.util.GPEnergyFormat;
import java.util.ArrayList;
import net.neoforged.fml.ModList;

/**
 * 机器自带的端口作为物品时的形态。
 *
 * <p>有两件事是普通 {@link BlockItem} 做不到的。其一，名称必须带上以该等级自身颜色渲染的电压等级，
 * 这样箱子里一排部件读起来像一条阶梯，而不是一墙的“ULV/LV/MV”文字；其二，部件要说明它能装什么、
 * 能接受什么，而这些只有等级知道。</p>
 *
 * <p>把种类、模式与等级带上物品正是为此：方块出于同样的原因把它们保存在字段里，而物品没有方块状态
 * 可以读回这些信息。</p>
 */
public class GPPortItem extends BlockItem {

    private static final String CONTROLS_HEADER = "tooltip.goldenparadigm.port.controls";
    /** 堆叠开关是物品/流体的概念；能量端口没有格子可供跨格。 */
    private static final String CONTROLS_SINGLE_CELL = "tooltip.goldenparadigm.port.controls.single_cell";
    /** 同一个开关在总成上的说法：它共享格子，而不是跨格占用。 */
    private static final String CONTROLS_SPLIT = "tooltip.goldenparadigm.port.controls.split";
    private static final String CONTROLS_AUTO_IO = "tooltip.goldenparadigm.port.controls.auto_io";

    private final PortKind kind;
    private final PortMode mode;
    private final PortTier tier;

    public GPPortItem(GPPortBlock block, Item.Properties properties) {
        super(block, properties);
        this.kind = block.kind();
        this.mode = block.mode();
        this.tier = block.portTier();
    }

    /**
     * 名称，其中电压等级带颜色。
     *
     * <p>由两个键拼成，而不是一个：完整名称是“LV输入总线”，而只给单个翻译字符串里的“LV”上色，
     * 无法不去猜测每种语言中该代码结束于何处。等级代码在这里写出，其余部分来自翻译。</p>
     */
    @Override
    public @NotNull Component getName(@NotNull ItemStack stack) {
        return Component.literal(this.tier.code()).withStyle(Style.EMPTY.withColor(this.tier.colour()))
                .append(Component.translatable(suffixKey()).withStyle(ChatFormatting.WHITE));
    }

    /** 去掉电压前缀后的部件名称，例如 {@code 输入总线}。 */
    private String suffixKey() {
        return "tooltip.goldenparadigm.port.name." + this.kind.id() + "_"
                + this.mode.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, Item.@NotNull TooltipContext context, List<Component> tooltip,
                                @NotNull TooltipFlag flag) {
        tooltip.add(capacityLine());
        if (this.kind == PortKind.ENERGY) {
            tooltip.add(rateLine());
        } else {
            tooltip.add(cellsLine());
        }
        if (this.kind == PortKind.GENERAL) {
            tooltip.add(holdsLine());
            tooltip.add(splitLine());
        }

        tooltip.add(Component.translatable(CONTROLS_HEADER).withStyle(ChatFormatting.WHITE));
        Component controls = this.kind == PortKind.ENERGY
                // 能量端口没有可供条目跨占的格子，所以它的界面没有堆叠开关，
                // 在这里列出会许诺一个并不存在的控件。
                ? Component.translatable(CONTROLS_AUTO_IO).withStyle(ChatFormatting.YELLOW)
                : Component.translatable(this.kind == PortKind.GENERAL
                                ? CONTROLS_SPLIT : CONTROLS_SINGLE_CELL)
                        .withStyle(ChatFormatting.YELLOW)
                        .append(Component.literal(" "))
                        .append(Component.translatable(CONTROLS_AUTO_IO)
                                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(controls);
    }

    /**
     * {@code 容纳：物品 / 流体 / 能量 / 化学品 / 源质}.
     *
     * <p>只有总成列出这一行。其他端口容纳什么已经写在名字里，这行只会重复；总成的名字不涉及内容，
     * 而玩家最先需要知道的正是机器能通过哪几种端口向它供料。</p>
     */
    private Component holdsLine() {
        List<String> kinds = new ArrayList<>();
        kinds.add(Component.translatable("gui.goldenparadigm.port.kind.item").getString());
        kinds.add(Component.translatable("gui.goldenparadigm.port.kind.fluid").getString());
        kinds.add(Component.translatable("gui.goldenparadigm.port.kind.energy").getString());
        if (ModList.get().isLoaded("mekanism")) {
            kinds.add(Component.translatable("gui.goldenparadigm.port.kind.chemical").getString());
        }
        if (ModList.get().isLoaded("thaumcraft")) {
            kinds.add(Component.translatable("gui.goldenparadigm.port.kind.essentia").getString());
        }
        return row("tooltip.goldenparadigm.port.holds", String.join(" / ", kinds));
    }

    /** {@code 容量：20 kFE}，流体端口则是 {@code 容量：3.05 kmB}。 */
    private Component capacityLine() {
        return row("tooltip.goldenparadigm.port.capacity", capacityText());
    }

    /** {@code 格数：9}，即端口的槽位或储罐数量，与它界面上报的数字相同。 */
    private Component cellsLine() {
        // 总成统计的是种类而不是格子，所以它用自己的说法，
        // 而不是借用会被读成槽位数的词。
        String key = this.kind == PortKind.GENERAL
                ? "tooltip.goldenparadigm.port.types"
                : "tooltip.goldenparadigm.port.cells";
        return row(key, String.valueOf(cells()));
    }

    /** {@code 最大输入：128FE/t} 或 {@code 最大输出：64FE/t}，与界面的标注一致。 */
    private Component rateLine() {
        boolean output = this.mode == PortMode.OUTPUT;
        String label = output
                ? "tooltip.goldenparadigm.port.max_output"
                : "tooltip.goldenparadigm.port.max_input";
        var rate = output
                ? PortEnergyTiers.outputTransferExact(this.tier.level())
                : PortEnergyTiers.transferExact(this.tier.level());
        return row(label, GPEnergyFormat.formatWithUnit(rate, "FE/t"));
    }

    /** 端口的总容量，使用其界面所用的单位。 */
    private String capacityText() {
        return switch (this.kind) {
            case ITEM -> GPEnergyFormat.formatWithUnit(
                    (long) this.tier.itemSlots() * this.tier.slotLimit(), "");
            case FLUID -> GPEnergyFormat.formatWithUnit(
                    (long) this.tier.fluidTanks() * this.tier.tankCapacity(), "mB");
            case ENERGY -> GPEnergyFormat.formatWithUnit(
                    this.mode == PortMode.OUTPUT
                            ? PortEnergyTiers.outputCapacityExact(this.tier.level())
                            : PortEnergyTiers.capacityExact(this.tier.level()), "FE");
            case CHEMICAL -> GPEnergyFormat.formatWithUnit(
                    (long) this.tier.chemicalTanks() * this.tier.chemicalTankCapacity(), "");
            case ESSENTIA -> GPEnergyFormat.formatWithUnit(
                    (long) this.tier.essentiaTanks() * this.tier.essentiaTankCapacity(), "");
            case GENERAL -> GPEnergyFormat.formatWithUnit(this.tier.generalBytes(), "B");
        };
    }

    /** 端口提供的格子数：物品为槽位，流体为储罐。 */
    private int cells() {
        return switch (this.kind) {
            case ITEM -> this.tier.itemSlots();
            case FLUID -> this.tier.fluidTanks();
            case ENERGY -> 0;
            case CHEMICAL -> this.tier.chemicalTanks();
            case ESSENTIA -> this.tier.essentiaTanks();
            // 总成统计的是种类而非槽位：它提示框的第二行会说明这一点。
            case GENERAL -> this.tier.generalTypes();
        };
    }

    /**
     * {@code 格数：120（均分时每类 30），每格 2.15 G 字节}.
     *
     * <p>上面的行给出总量，这一行说明它们如何分配。否则读到“60 种”的玩家无从知道总成实际有多少
     * 格子，而一个装满的总成若某部分再多一桶都装不下，他只会把它当成坏掉了。</p>
     *
     * <p>两种排布都要写明，因为提示框无从得知已放置的部件用的是哪一种——开关是按方块保存的，
     * 而物品不携带状态。只报配额，在输入侧会被读成承诺，而那里可能有一种就占满了整个部件。</p>
     *
     * <p>这里也给出单格数值，因为顶级端口达不到名义总量：单格是 {@code int} 宽度，
     * 因此 MAX 每格落在 2,147,483,647 就停住了。</p>
     */
    private Component splitLine() {
        return row("tooltip.goldenparadigm.port.split",
                Component.translatable("tooltip.goldenparadigm.port.split.value",
                        this.tier.generalTotalCells(),
                        this.tier.generalCellsForKind(0),
                        // 单位随数字一起传递，前缀才粘得住它：“2.15 GB”而不是“2.15 G B”。
                        // 把“B”留在翻译里会让两者分开。
                        GPEnergyFormat.formatWithUnit(this.tier.generalCellBytes(), "B")).getString());
    }

    /** 白色标签加黄色数值。 */
    private static Component row(String labelKey, String value) {
        return Component.translatable(labelKey).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(value).withStyle(ChatFormatting.YELLOW));
    }
}
