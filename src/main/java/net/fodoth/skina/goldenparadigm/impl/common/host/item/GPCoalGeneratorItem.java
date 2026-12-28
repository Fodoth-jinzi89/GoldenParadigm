package net.fodoth.skina.goldenparadigm.impl.common.host.item;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostItem;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostItemPart;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * 燃煤发电机的物品：结构清单按 5×3×4 描述，不显示超频 / 并行控件行。
 */
public class GPCoalGeneratorItem extends AbstractGPHostItem {

    private static final String KIND = "tooltip.goldenparadigm.coal_generator.kind.value";

    public GPCoalGeneratorItem(Block block, Properties properties, String casingKey) {
        super(block, properties, casingKey);
    }

    @Override
    protected int sizeX() {
        return 5;
    }

    @SuppressWarnings("RedundantMethodOverride")
    @Override
    protected int sizeY() {
        return 3;
    }

    @Override
    protected int sizeZ() {
        return 4;
    }

    @Override
    protected int coilCount() {
        return 0;
    }

    @Override
    protected String kindKey() {
        return KIND;
    }

    /** 固定 1 并行且无法超频，不显示控件电路行。 */
    @Override
    protected boolean showsCircuitLine() {
        return false;
    }

    /** 不接受能源仓，不显示双仓升压说明。 */
    @Override
    protected boolean showsBoostLine() {
        return false;
    }

    /** 没有批量模式，内置控件清单里不列出它。 */
    @Override
    protected String controlsListKey() {
        return "tooltip.goldenparadigm.coal_generator.controls.list";
    }

    @Override
    protected List<GPHostItemPart> parts() {
        return List.of(
                new GPHostItemPart(MIN_SHELLS, casingKey()),
                new GPHostItemPart(0, "tooltip.goldenparadigm.chemical_reactor.part.input_any"),
                new GPHostItemPart(0, "tooltip.goldenparadigm.chemical_reactor.part.output_any"),
                new GPHostItemPart(1, "tooltip.goldenparadigm.coal_generator.part.dynamo"));
    }
}
