package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipes;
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
public class GPAdvancedReactorBlockEntity extends GPMachineBlockEntity {

    public static final String MACHINE_ID = "advanced_chemical_reactor";

    /** 每个可达电压等级提供的并行份数。 */
    public static final int PARALLEL_PER_TIER = 4;

    public GPAdvancedReactorBlockEntity(BlockPos pos, BlockState state) {
        this(GPAdvancedReactorMultiblock.MACHINE_ENTITY.get(), pos, state);
    }

    public GPAdvancedReactorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public String getMachineId() {
        return MACHINE_ID;
    }

    @Override
    protected Block casingBlock() {
        return GPMultiblockBlocks.SHELL_PP.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.advanced_chemical_plant_controller";
    }

    /** 自己的配方集在前，基础釜的在后：升级机器时旧配方向仍然可用。 */
    @Override
    protected List<RecipeType<GPChemicalReactionRecipe>> recipeTypes() {
        return List.of(
                GPAdvancedReactionRecipes.TYPE.get(),
                GPChemicalReactionRecipes.TYPE.get());
    }

    @Override
    protected MenuType<?> menuType() {
        return GPAdvancedReactorMultiblock.MENU.get();
    }

    /** 可达电压等级（含双仓升压）每级提供四份并行。 */
    @Override
    public int machineParallelCeiling() {
        return effectiveEnergyTier() * PARALLEL_PER_TIER;
    }
}
