package net.fodoth.skina.goldenparadigm.impl.client.tool;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.config.GPClientConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * 建筑手杖界面的非固定方块选择历史。
 *
 * <p>固定方块（{@code #goldenparadigm:stepstone} 标签里的浮空/垫脚方块）永远排在最前，
 * 不进入历史。其余方块按后进在前记录，超过客户端配置上限时从末尾淘汰。</p>
 */
public final class GPJizhiStaffHistory {

    private static final TagKey<Item> STEPSTONE_TAG = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "stepstone"));

    private static final List<Item> HISTORY = new ArrayList<>();

    private GPJizhiStaffHistory() {
    }

    public static boolean isFixed(Item item) {
        return BuiltInRegistries.ITEM.getTag(STEPSTONE_TAG)
                .map(tag -> tag.stream().anyMatch(holder -> holder.value() == item))
                .orElse(false);
    }

    public static void record(Item item) {
        if (!(item instanceof BlockItem) || isFixed(item)) {
            return;
        }
        int limit = GPClientConfig.jizhiStaffHistoryLimit();
        if (limit <= 0) {
            HISTORY.clear();
            return;
        }
        HISTORY.remove(item);
        HISTORY.add(0, item);
        while (HISTORY.size() > limit) {
            HISTORY.remove(HISTORY.size() - 1);
        }
    }

    public static List<Item> items() {
        int limit = GPClientConfig.jizhiStaffHistoryLimit();
        if (limit <= 0) {
            HISTORY.clear();
            return List.of();
        }
        if (HISTORY.size() > limit) {
            HISTORY.subList(limit, HISTORY.size()).clear();
        }
        List<Item> result = new ArrayList<>();
        for (Item item : HISTORY) {
            if (item instanceof BlockItem && !isFixed(item)) {
                result.add(item);
            }
        }
        return List.copyOf(result);
    }
}
