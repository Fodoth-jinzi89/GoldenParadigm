package net.fodoth.skina.goldenparadigm.impl.common.shell.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.tier.GPColorTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 电压等级机壳的物品。
 *
 * <p>方块本身不携带等级，等级也不进 blockstate——那样捡起来就看不见了。
 * 所以等级挂在这个物品上，只在 tooltip 里用电压自己的颜色写出来。</p>
 */
public class GPShellItem extends BlockItem {

    private static final String TIER_LABEL = "tooltip.goldenparadigm.shell.tier";

    private final GPColorTier tier;

    public GPShellItem(Block block, Item.Properties properties, GPColorTier tier) {
        super(block, properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, Item.@NotNull TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        // 标签用白色，等级本身用这个电压的颜色：同一行里两种颜色，玩家一眼就能对上电压。
        tooltip.add(Component.translatable(TIER_LABEL).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(this.tier.code())
                        .withStyle(Style.EMPTY.withColor(this.tier.colour()))));
    }
}
