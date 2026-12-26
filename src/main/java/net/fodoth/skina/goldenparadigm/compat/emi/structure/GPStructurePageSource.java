package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 一张结构页的数据来源。
 *
 * <p>可以是 {@code multiblock/structures} 里的 JSON，也可以是 ValkyrieLib 这类
 * 代码式多方块；EMI/JEI 页只负责画，不关心模型从哪里来。</p>
 */
public interface GPStructurePageSource {

    ResourceLocation id();

    /** 投影仪用来判断拷贝数据是否适用于某台主机的结构 id；默认与页面 id 相同。 */
    default ResourceLocation structureId() {
        return id();
    }

    int tierCount();

    @Nullable
    GPStructureModel model(int tier);

    String titleKey();

    List<ItemStack> catalysts();

    /** 外部结构没有本模组的端口家族，候选栏直接平铺这一格的全部可选方块。 */
    default boolean flatCandidates() {
        return false;
    }
}
