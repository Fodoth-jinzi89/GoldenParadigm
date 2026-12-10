package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 结构文件里一个符号可以在该位置放什么方块。
 *
 * <p>预览页的候选列表和多方块校验都从这里取，避免各写一份“什么算机壳、什么算端口”的推断。
 * 规则只有两条：{@code #tag} 取标签内容并把通用机壳排在最前，显式 id 就是那一个方块。</p>
 *
 * <p>命名空间写成这里的常量，而不是去读主模组类的 {@code MODID}：这样 api 包不依赖主模组类，
 * 单独拿出来也能编译。它是模组的固定 id，改动只可能跟随模组 id 一起发生。</p>
 */
public final class GPStructureCandidates {

    /** 本模组命名空间；用于认出“通用机壳”这一格。 */
    private static final String NAMESPACE = "goldenparadigm";

    private static final ResourceLocation SHELL =
            ResourceLocation.fromNamespaceAndPath(NAMESPACE, "shell_pe");

    private GPStructureCandidates() {
    }

    public static List<ItemStack> forKey(@Nullable String key) {
        if (key == null) {
            return List.of();
        }
        if (key.startsWith("#")) {
            return forTag(key.substring(1));
        }
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) {
            return List.of();
        }
        return BuiltInRegistries.BLOCK.getOptional(id)
                .map(block -> List.of(new ItemStack(block)))
                .orElse(List.of());
    }

    private static List<ItemStack> forTag(String value) {
        ResourceLocation tagId = ResourceLocation.tryParse(value);
        if (tagId == null) {
            return List.of();
        }
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, tagId);
        List<ItemStack> shells = new ArrayList<>();
        List<ItemStack> others = new ArrayList<>();
        BuiltInRegistries.BLOCK.getTag(tag).ifPresent(holders -> holders.forEach(holder -> {
            Block block = holder.value();
            if (SHELL.equals(BuiltInRegistries.BLOCK.getKey(block))) {
                shells.add(new ItemStack(block));
            } else {
                others.add(new ItemStack(block));
            }
        }));
        List<ItemStack> ordered = new ArrayList<>(shells.size() + others.size());
        ordered.addAll(shells);
        ordered.addAll(others);
        return List.copyOf(ordered);
    }
}
