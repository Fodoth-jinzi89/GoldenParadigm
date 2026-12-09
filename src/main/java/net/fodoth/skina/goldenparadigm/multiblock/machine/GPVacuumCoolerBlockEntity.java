package net.fodoth.skina.goldenparadigm.multiblock.machine;

import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPChemicalReactionRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 真空冷冻机的方块实体。
 *
 * <p>它只跑自己的冷却配方集：这是一台不同的机器，不是换机壳的反应釜。</p>
 */
public class GPVacuumCoolerBlockEntity extends GPMachineBlockEntity {

    public static final String MACHINE_ID = "vacuum_cooler";

    public GPVacuumCoolerBlockEntity(BlockPos pos, BlockState state) {
        this(GPVacuumCoolerMultiblock.MACHINE_ENTITY.get(), pos, state);
    }

    public GPVacuumCoolerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public String getMachineId() {
        return MACHINE_ID;
    }

    @Override
    protected Block casingBlock() {
        return GPMultiblockBlocks.SHELL_ALUMINUM.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.vacuum_cooler_controller";
    }

    @Override
    protected List<RecipeType<GPChemicalReactionRecipe>> recipeTypes() {
        return List.of(GPVacuumCoolingRecipes.TYPE.get());
    }

    @Override
    protected MenuType<?> menuType() {
        return GPVacuumCoolerMultiblock.MENU.get();
    }
}
