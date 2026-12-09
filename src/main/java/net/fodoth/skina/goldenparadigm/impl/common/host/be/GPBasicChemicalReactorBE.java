package net.fodoth.skina.goldenparadigm.impl.common.host.be;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 基础化学反应釜。
 *
 * <p>只是模板机器 {@link AbstractGPHostBE} 的一层配置：结构文件、机壳、窗口与配方集。</p>
 */
public class GPBasicChemicalReactorBE extends AbstractGPHostBE {

    public static final String MACHINE_ID = "chemical_reactor";

    public GPBasicChemicalReactorBE(BlockPos pos, BlockState state) {
        this(GPBlockEntities.BASIC_REACTOR.get(), pos, state);
    }

    public GPBasicChemicalReactorBE(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        return GPBlocks.SHELL_PE.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.chemical_plant_controller";
    }

    @Override
    protected MenuType<?> menuType() {
        return GPMenus.BASIC_REACTOR.get();
    }

    @Override
    protected List<RecipeType<GPRecipe>> recipeTypes() {
        return List.of(GPRecipeTypes.CHEMICAL_REACTION.get());
    }
}
