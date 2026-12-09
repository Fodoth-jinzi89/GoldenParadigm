package net.fodoth.skina.goldenparadigm.impl.common.host.be;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 进阶反应釜的方块实体。
 *
 * <p>与基础釜相比只有三处不同：聚丙烯机壳、自己的结构文件、自己的配方集。其余调度、存储与界面全部继承。</p>
 */
public class GPAdvancedChemicalReactorBlockBE extends AbstractGPHostBE {

    public static final String MACHINE_ID = "advanced_chemical_reactor";

    /** 每个可达电压等级提供的并行份数。 */
    public static final int PARALLEL_PER_TIER = 4;

    public GPAdvancedChemicalReactorBlockBE(BlockPos pos, BlockState state) {
        this(GPBlockEntities.ADVANCED_REACTOR.get(), pos, state);
    }

    public GPAdvancedChemicalReactorBlockBE(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public String getMachineId() {
        return MACHINE_ID;
    }

    @Override
    protected String structureName() {
        return MACHINE_ID;
    }

    @Override
    protected Block casingBlock() {
        return GPBlocks.SHELL_PP.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.advanced_chemical_plant_controller";
    }

    /** 自己的配方集在前，基础釜的在后：升级机器时旧配方向仍然可用。 */
    @Override
    protected List<RecipeType<GPRecipe>> recipeTypes() {
        return List.of(
                GPRecipeTypes.ADVANCED_REACTION.get(),
                GPRecipeTypes.CHEMICAL_REACTION.get());
    }

    @Override
    protected MenuType<?> menuType() {
        return GPMenus.ADVANCED_REACTOR.get();
    }

    /** 可达电压等级（含双仓升压）每级提供四份并行。 */
    @Override
    public int machineParallelCeiling() {
        return effectiveEnergyTier() * PARALLEL_PER_TIER;
    }
}
