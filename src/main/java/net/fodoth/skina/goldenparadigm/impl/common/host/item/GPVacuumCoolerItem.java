package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostItemPart;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostItemShape;

import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * 真空冷冻机的物品：名称与结构清单都按冷冻机自己的形状描述。
 *
 * <p>这台机器的机壳标签故意不含化学品料斗与要素罐，所以清单里也不能列它们。</p>
 */
public class GPVacuumCoolerItem extends AbstractGPHostItem {

    private static final String KIND = "tooltip.goldenparadigm.vacuum_cooler.kind.value";

    private static final int TIER_TWO_EXTRA = 226;

    private static final String PART_INPUT_BUS =
            "tooltip.goldenparadigm.chemical_reactor.part.input_bus";
    private static final String PART_FLUID_INPUT =
            "tooltip.goldenparadigm.chemical_reactor.part.fluid_input";
    private static final String PART_OUTPUT_BUS =
            "tooltip.goldenparadigm.chemical_reactor.part.output_bus";
    private static final String PART_FLUID_OUTPUT =
            "tooltip.goldenparadigm.chemical_reactor.part.fluid_output";
    private static final String PART_GENERAL_INPUT =
            "tooltip.goldenparadigm.chemical_reactor.part.general_input";
    private static final String PART_GENERAL_OUTPUT =
            "tooltip.goldenparadigm.chemical_reactor.part.general_output";
    private static final String PART_ENERGY_INPUT =
            "tooltip.goldenparadigm.chemical_reactor.part.energy_input";

    public GPVacuumCoolerItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    public int tierCount() {
        return 2;
    }

    @Override
    protected GPHostItemShape shapeOf(int tier) {
        GPHostItemShape base = super.shapeOf(tier);
        if (tier < 2) {
            return new GPHostItemShape(1, 3, 3, 3, 2, 0, MIN_SHELLS, 0, base.parts());
        }
        return new GPHostItemShape(2, 9, 9, 6, 3, 0, MIN_SHELLS,
                TIER_TWO_EXTRA, base.parts());
    }

    @Override
    protected String kindKey() {
        return KIND;
    }

    @Override
    protected List<GPHostItemPart> parts() {
        return List.of(
                new GPHostItemPart(MIN_SHELLS, casingKey()),
                new GPHostItemPart(0, PART_INPUT_BUS),
                new GPHostItemPart(0, PART_FLUID_INPUT),
                new GPHostItemPart(0, PART_OUTPUT_BUS),
                new GPHostItemPart(0, PART_FLUID_OUTPUT),
                new GPHostItemPart(0, PART_GENERAL_INPUT),
                new GPHostItemPart(0, PART_GENERAL_OUTPUT),
                new GPHostItemPart(0, PART_ENERGY_INPUT));
    }
}
