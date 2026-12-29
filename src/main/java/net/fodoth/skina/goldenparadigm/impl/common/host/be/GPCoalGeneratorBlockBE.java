package net.fodoth.skina.goldenparadigm.impl.common.host.be;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStructureProblem;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortBinding;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPMatchedRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeInput;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructure;
import net.fodoth.skina.goldenparadigm.api.util.GPColorTier;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.impl.common.shell.block.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.network.packet.S2CReactionProductsPacket;
import net.fodoth.skina.goldenparadigm.network.packet.S2CRecipeLockPacket;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.fodoth.skina.goldenparadigm.util.GPItemPickupUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 燃煤发电机的方块实体。
 *
 * <p>产能机器：不消耗能源仓的电，而是把燃料热值按动力仓等级写成 FE 注入动力仓。
 * 固定 1 并行、无法超频；结构要求恰好一个动力仓（可替换任意铜质机壳），不接受能源仓。</p>
 */
public class GPCoalGeneratorBlockBE extends AbstractGPHostBE {

    public static final String MACHINE_ID = "coal_generator";

    public GPCoalGeneratorBlockBE(BlockPos pos, BlockState state) {
        this(GPBlockEntities.COAL_GENERATOR.get(), pos, state);
    }

    public GPCoalGeneratorBlockBE(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        return GPBlocks.SHELL_ULV.get();
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.coal_generator_controller";
    }

    @Override
    protected List<RecipeType<GPRecipe>> recipeTypes() {
        return List.of(GPRecipeTypes.COAL_GENERATOR.get());
    }

    /** 每一份出现在输入端口里的熔炉燃料或流体燃料生成一条兜底候选配方。 */
    @Override
    protected List<GPRecipe> extraRecipes(Level level, GPRecipeInput input) {
        List<GPRecipe> recipes = new ArrayList<>();
        Set<GPCoalGeneratorFuel.FuelKey> overridden =
                GPCoalGeneratorFuel.overrideKeys(level.getRecipeManager());
        Set<ResourceLocation> seenItems = new HashSet<>();
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!seenItems.add(itemId)
                    || overridden.contains(new GPCoalGeneratorFuel.FuelKey(
                            GPRecipeStackKind.ITEM, itemId))) {
                continue;
            }
            GPCoalGeneratorRecipe recipe = GPCoalGeneratorFuel.recipeFor(stack);
            if (recipe != null) {
                recipes.add(recipe);
            }
        }
        Set<ResourceLocation> seenFluids = new HashSet<>();
        for (FluidStack stack : input.fluids()) {
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation rawFluidId = BuiltInRegistries.FLUID.getKey(stack.getFluid());
            ResourceLocation fluidId = rawFluidId == null
                    ? null : GPCoalGeneratorFuel.canonicalFluidId(rawFluidId);
            if (fluidId == null || !seenFluids.add(fluidId)
                    || overridden.contains(new GPCoalGeneratorFuel.FuelKey(
                            GPRecipeStackKind.FLUID, fluidId))) {
                continue;
            }
            GPCoalGeneratorRecipe recipe = GPCoalGeneratorFuel.fluidRecipeFor(
                    fluidId, level.getRecipeManager());
            if (recipe != null) {
                recipes.add(recipe);
            }
        }
        return recipes;
    }

    /** 锁定的动态燃料配方按合成 id 还原，其余仍交给配方管理器。 */
    @Nullable
    @Override
    protected GPRecipe resolveRecipe(Level level, ResourceLocation id) {
        GPCoalGeneratorRecipe fuel = GPCoalGeneratorFuel.recipeForId(
                id, level.getRecipeManager());
        return fuel != null ? fuel : super.resolveRecipe(level, id);
    }

    /** 动态燃料配方没有配方管理器记录，用稳定合成 id 保存锁定与运行中状态。 */
    @Nullable
    @Override
    protected ResourceLocation recipeIdOf(GPMatchedRecipe matched) {
        ResourceLocation managed = super.recipeIdOf(matched);
        if (managed != null) {
            return managed;
        }
        return matched.recipe() instanceof GPCoalGeneratorRecipe recipe
                ? GPCoalGeneratorFuel.recipeIdOf(recipe) : null;
    }

    @Override
    protected MenuType<?> menuType() {
        return GPMenus.COAL_GENERATOR.get();
    }

    /** 用本机自己的菜单类型开窗：界面类由菜单类型决定，不能借用别的机器的。 */
    @Override
    protected AbstractContainerMenu createHostMenu(int containerId, @NotNull Inventory inventory) {
        return GPMultiblockMenu.create(menuType(), containerId, inventory, this);
    }

    @Override
    protected boolean isGenerator() {
        return true;
    }

    /** ULV 动力仓输出 32 FE/t；LV 及以上输出 128 FE/t。 */
    @Override
    protected int generatorPowerPerTick(GPPortTier tier) {
        return tier == GPPortTier.ULV ? 32 : 128;
    }

    /** 固定 1 并行，玩家设置不生效。 */
    @Override
    public int machineParallelCeiling() {
        return 1;
    }

    /** 无法超频：忽略任何超频上限写入。 */
    @Override
    public void setOverclockLimit(int limit) {
    }

    /** 固定 1 并行：忽略任何并行上限写入。 */
    @Override
    public void setParallelLimit(int limit) {
    }

    /** 燃煤发电机没有批量模式模块：状态位也不报告它。 */
    @Override
    public int getStateFlags() {
        return super.getStateFlags() & ~AbstractGPHostMenu.FLAG_BATCH_MODE;
    }

    /** 燃煤发电机没有批量模式：拒绝任何批量按钮写入。 */
    @Override
    public boolean handleMenuButton(Player player, int button) {
        if (button == AbstractGPHostMenu.BUTTON_TOGGLE_BATCH) {
            return false;
        }
        return super.handleMenuButton(player, button);
    }

    /** 产能机器不读取任何能源输入端口。 */
    @Override
    public List<IEnergyStorage> getEnergyInputHandlers() {
        return List.of();
    }

    /**
     * 结构校验：保留机壳数量检查，另外要求不接受能源输入仓且有且只有一个能量出口。
     *
     * <p>能量出口可以是动力仓，也可以是开启"参与频道能源"的输出总成；后者同时承接物品与电量。
     * 关闭该开关的输出总成只算物品/流体出口，不参与这里的计数。</p>
     */
    @Override
    protected @Nullable GPHostStructureProblem validateStructure(GPStructure structure) {
        GPHostStructureProblem base = super.validateStructure(structure);
        if (base != null) {
            return base;
        }
        int dynamos = 0;
        for (GPPortBinding port : structure.getPorts()) {
            if (port.kind() == GPPortKind.ENERGY && port.mode() == GPPortMode.INPUT) {
                return GPHostStructureProblem.expectedBlock(port.pos(), casingBlock(),
                        Component.translatable(
                                "message.goldenparadigm.coal_generator.no_energy_hatch"));
            }
            if (isGeneratorEnergyOutlet(port)) {
                dynamos++;
            }
        }
        if (dynamos != 1) {
            return GPHostStructureProblem.dynamoCount(dynamos, 1,
                    Component.translatable(
                            "message.goldenparadigm.coal_generator.one_dynamo"));
        }
        return null;
    }

    /** 端口面板直接使用本机的机壳，面板索引表在注册表里。 */
    @Override
    protected int portCasingIndex(Block casing) {
        return GPBlocks.casingIndex(casing);
    }

    /** 结构失效后端口回到自己电压等级的外壳。 */
    @Override
    protected int tierShellIndex(GPColorTier tier) {
        return GPBlocks.tierShellIndex(tier);
    }

    /** 结构中的线圈随运行状态点亮或熄灭。 */
    @Override
    protected void applyCoilLamp(BlockPos pos, BlockState state, boolean lit) {
        if (this.level == null
                || !(state.getBlock() instanceof GPCoilBlock)
                || state.getValue(GPCoilBlock.LIT) == lit) {
            return;
        }
        this.level.setBlock(pos, state.setValue(GPCoilBlock.LIT, lit), 3);
    }

    /** 结构自检间隔跟随配置。 */
    @Override
    protected int structureScanIntervalTicks() {
        return GPMultiblockConfig.structureScanIntervalTicks();
    }

    /** 空闲找配方的间隔跟随配置。 */
    @Override
    protected int recipeSearchIntervalTicks() {
        return GPMultiblockConfig.recipeSearchIntervalTicks();
    }

    /** 批次最短时长跟随配置。 */
    @Override
    protected int batchMinTicks() {
        return GPMultiblockConfig.batchMinTicks();
    }

    /** 期望结算阈值跟随配置。 */
    @Override
    protected int batchExpectationThreshold() {
        return GPMultiblockConfig.batchExpectationThreshold();
    }

    /** 拆下来的部件走本模组的拾取流程：直接进背包，装不下的留在原地。 */
    @Override
    protected void collectForPlayer(Player player, ItemStack stack, Vec3 origin) {
        if (this.level != null) {
            GPItemPickupUtil.collect(player, stack, this.level, origin);
        }
    }

    /** 产物广播发到机器周围。 */
    @Override
    protected void broadcastProductsNearby(
            ServerLevel level, List<GPRecipeStack> products, int processingTime) {
        PacketDistributor.sendToPlayersNear(level, null,
                this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D,
                PRODUCT_BROADCAST_RADIUS,
                new S2CReactionProductsPacket(this.worldPosition, products, processingTime));
    }

    /** 打开界面时补发产物与锁定配方。 */
    @Override
    protected void sendMachineStateToPlayer(
            ServerPlayer player, List<GPRecipeStack> products, int processingTime,
            @Nullable ResourceLocation lockedRecipe) {
        PacketDistributor.sendToPlayer(player,
                new S2CReactionProductsPacket(this.worldPosition, products, processingTime));
        PacketDistributor.sendToPlayer(player,
                new S2CRecipeLockPacket(this.worldPosition, lockedRecipe));
    }

    /** 锁定变化广播给周围客户端。 */
    @Override
    protected void broadcastRecipeLockNearby(
            ServerLevel level, @Nullable ResourceLocation lockedRecipe) {
        PacketDistributor.sendToPlayersNear(level, null,
                this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D,
                PRODUCT_BROADCAST_RADIUS,
                new S2CRecipeLockPacket(this.worldPosition, lockedRecipe));
    }
}
