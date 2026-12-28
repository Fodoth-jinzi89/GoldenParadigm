package net.fodoth.skina.goldenparadigm.impl.common.host.be;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.util.GPColorTier;
import net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig;
import net.fodoth.skina.goldenparadigm.impl.common.host.inventory.GPMultiblockMenu;
import net.fodoth.skina.goldenparadigm.impl.common.shell.block.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.network.packet.S2CReactionProductsPacket;
import net.fodoth.skina.goldenparadigm.network.packet.S2CRecipeLockPacket;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.util.GPItemPickupUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 进阶反应釜的方块实体。
 *
 * <p>与基础釜相比只有四处不同：聚丙烯机壳、自己的结构文件、自己的配方集，以及每级四份的并行上限。
 * 其余调度、存储与界面全部继承。</p>
 *
 * <p>模板里的钩子——窗口工厂、端口面板、线圈点亮、配置间隔、产物投递与网络广播——
 * 在这里接上本模组的具体实现：{@code api} 只描述"何时需要什么"，具体是哪个窗口类、
 * 哪张面板、哪个包，都属于实现层。</p>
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

    /** 用本机自己的菜单类型开窗：界面类由菜单类型决定，不能借用别的机器的。 */
    @Override
    protected AbstractContainerMenu createHostMenu(int containerId, @NotNull Inventory inventory) {
        return GPMultiblockMenu.create(menuType(), containerId, inventory, this);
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
