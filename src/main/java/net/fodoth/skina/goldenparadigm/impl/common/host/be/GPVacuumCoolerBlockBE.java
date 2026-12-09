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
 * 真空冷冻机的方块实体。
 *
 * <p>它只跑自己的冷却配方集：这是一台不同的机器，不是换机壳的反应釜。</p>
 */
public class GPVacuumCoolerBlockBE extends AbstractGPHostBE {

    public static final String MACHINE_ID = "vacuum_cooler";

    public GPVacuumCoolerBlockBE(BlockPos pos, BlockState state) {
        this(GPBlockEntities.VACUUM_COOLER.get(), pos, state);
    }

    public GPVacuumCoolerBlockBE(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        return GPBlocks.SHELL_ALUMINUM.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.vacuum_cooler_controller";
    }

    @Override
    protected List<RecipeType<GPRecipe>> recipeTypes() {
        return List.of(GPRecipeTypes.VACUUM_COOLING.get());
    }

    @Override
    protected MenuType<?> menuType() {
        return GPMenus.VACUUM_COOLER.get();
    }
}
