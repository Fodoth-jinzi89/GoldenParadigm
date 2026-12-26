package net.fodoth.skina.goldenparadigm.compat.emi.structure;

import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 从 {@code multiblock/structures} JSON 读取的结构页数据来源。 */
public record GPJsonStructurePageSource(ResourceLocation id, ResourceLocation baseStructure,
                                        ResourceLocation t2Structure, String titleKey,
                                        List<ItemStack> catalysts)
        implements GPStructurePageSource {

    @Override
    public ResourceLocation structureId() {
        return this.baseStructure;
    }

    @Override
    public int tierCount() {
        return GPStructurePatterns.layout(this.t2Structure) != null ? 2 : 1;
    }

    @Override
    public GPStructureModel model(int tier) {
        return GPStructureModel.of(tier <= 1 ? this.baseStructure : this.t2Structure);
    }
}
