package net.fodoth.skina.goldenparadigm.impl.common.projector;

import net.fodoth.skina.goldenparadigm.impl.client.projector.GPProjectionClient;
import net.fodoth.skina.goldenparadigm.event.GPCommonEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 投影仪物品。
 *
 * <p>行为全部由事件处理器接管，物品本身只是一个可拿在手里的标记：右键/左键都在
 * {@link GPCommonEvents}（通用）与 {@link GPProjectionClient}
 * （客户端）里，这样服务端与客户端看到的是同一套交互顺序。</p>
 *
 * <p>结构页的“拷贝至投影仪”会把当前等级与方块替换状态写进 {@code CUSTOM_DATA}；
 * 之后投影与一键建造优先读取这份数据，不再按手持数量推断等级。</p>
 */
public class GPProjectorItem extends Item {

    private static final String TAG_STRUCTURE = "ProjectorStructure";
    private static final String TAG_TIER = "ProjectorTier";
    private static final String TAG_TITLE = "ProjectorTitle";
    private static final String TAG_EDITS = "ProjectorEdits";
    private static final String TAG_EDIT_X = "x";
    private static final String TAG_EDIT_Y = "y";
    private static final String TAG_EDIT_Z = "z";
    private static final String TAG_EDIT_BLOCK = "block";

    public GPProjectorItem(Properties properties) {
        super(properties);
    }

    /** 从结构页拷贝到投影仪上的结构数据。 */
    public record CopiedStructure(ResourceLocation structure, int tier, String titleKey,
                                  Map<BlockPos, Block> edits) {
        public CopiedStructure {
            edits = Map.copyOf(edits);
            titleKey = titleKey == null ? "" : titleKey;
        }
    }

    @Nullable
    public static CopiedStructure copiedStructure(@NotNull ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(TAG_STRUCTURE, Tag.TAG_STRING)) {
            return null;
        }
        ResourceLocation structure = ResourceLocation.tryParse(tag.getString(TAG_STRUCTURE));
        if (structure == null) {
            return null;
        }
        int tier = Math.max(1, tag.getInt(TAG_TIER));
        String titleKey = tag.contains(TAG_TITLE, Tag.TAG_STRING)
                ? tag.getString(TAG_TITLE)
                : "gui.goldenparadigm.structure." + structure.getPath();
        Map<BlockPos, Block> edits = new LinkedHashMap<>();
        ListTag list = tag.getList(TAG_EDITS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            BlockPos pos = new BlockPos(entry.getInt(TAG_EDIT_X), entry.getInt(TAG_EDIT_Y),
                    entry.getInt(TAG_EDIT_Z));
            ResourceLocation blockId = ResourceLocation.tryParse(entry.getString(TAG_EDIT_BLOCK));
            if (blockId == null) {
                continue;
            }
            BuiltInRegistries.BLOCK.getOptional(blockId)
                    .ifPresent(block -> edits.put(pos, block));
        }
        return new CopiedStructure(structure, tier, titleKey, edits);
    }

    public static void setCopiedStructure(@NotNull ItemStack stack,
                                          @NotNull CopiedStructure copied) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        tag.putString(TAG_STRUCTURE, copied.structure().toString());
        tag.putInt(TAG_TIER, copied.tier());
        tag.putString(TAG_TITLE, copied.titleKey());
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, Block> entry : copied.edits().entrySet()) {
            CompoundTag edit = new CompoundTag();
            edit.putInt(TAG_EDIT_X, entry.getKey().getX());
            edit.putInt(TAG_EDIT_Y, entry.getKey().getY());
            edit.putInt(TAG_EDIT_Z, entry.getKey().getZ());
            edit.putString(TAG_EDIT_BLOCK,
                    BuiltInRegistries.BLOCK.getKey(entry.getValue()).toString());
            list.add(edit);
        }
        tag.put(TAG_EDITS, list);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    /** 清除投影仪上的拷贝数据与附魔光效。 */
    public static void clearCopiedStructure(@NotNull ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            tag.remove(TAG_STRUCTURE);
            tag.remove(TAG_TIER);
            tag.remove(TAG_TITLE);
            tag.remove(TAG_EDITS);
            if (tag.isEmpty()) {
                stack.remove(DataComponents.CUSTOM_DATA);
            } else {
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            }
        }
        stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull Item.TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        CopiedStructure copied = copiedStructure(stack);
        if (copied == null) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.goldenparadigm.projector.structure")
                .withStyle(ChatFormatting.WHITE)
                .append(Component.translatable(copied.titleKey()).withStyle(ChatFormatting.YELLOW)));
    }
}
