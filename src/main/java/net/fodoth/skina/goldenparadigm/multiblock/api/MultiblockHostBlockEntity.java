package net.fodoth.skina.goldenparadigm.multiblock.api;

import net.fodoth.skina.goldenparadigm.multiblock.api.recipe.MatchedMultiblockRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.api.recipe.MultiblockRecipeInput;
import net.fodoth.skina.goldenparadigm.multiblock.api.recipe.MultiblockRecipeMatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 多方块主机实体。
 *
 * <p>只负责结构扫描、成型、端口绑定与能量汇总。配方搜索、并行/批次/超频、产物投递等业务
 * 逻辑留在具体机器里，这样这一层可以被别的机器复用而不需要过度抽象。</p>
 */
public abstract class MultiblockHostBlockEntity extends BlockEntity
        implements MenuProvider, Nameable, Container {

    protected static final int STRUCTURE_CHECK_INTERVAL_TICKS = 200;

    @Nullable
    protected MultiblockStructure structure;
    @Nullable
    protected MatchedMultiblockRecipe activeRecipe;
    protected int progress;
    protected int maxProgress;
    protected int patternVersion;
    protected int structureCheckTick;
    protected int lastRecipeSearchVersion = -1;
    protected int lastInputSignature = Integer.MIN_VALUE;

    private int scanCountdown = 1;

    /** 控制器槽：GUI 里唯一一个真实容器槽，拆除时随机器一起归还。 */
    protected final ItemStackHandler controllerSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    };

    protected MultiblockHostBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract @Nullable net.minecraft.resources.ResourceLocation getPatternId();

    public abstract String getMachineId();

    protected abstract Block casingBlock();

    protected abstract MenuType<?> menuType();

    protected abstract String nameKey();

    protected int getEnergyCapacity() {
        return 0;
    }

    protected int getStructureCheckInterval() {
        return net.fodoth.skina.goldenparadigm.config.GPMultiblockConfig
                .structureScanIntervalTicks();
    }

    public @Nullable MultiblockStructure getStructure() {
        return this.structure;
    }

    /**
     * Whether the machine is assembled.
     *
     * <p>Cheap on purpose: it only asks whether a structure was matched and its chunks are loaded.
     * Live validity is checked by the periodic scan, so a player has a full scan interval to swap a
     * port without the machine dropping its shape.</p>
     */
    public boolean isFormed() {
        return this.structure != null && this.level != null
                && this.structure.isFullyLoaded(this.level);
    }

    protected @NotNull Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(MultiblockHostBlock.FACING)
                ? state.getValue(MultiblockHostBlock.FACING) : Direction.NORTH;
    }

    protected int roll() {
        BlockState state = getBlockState();
        return state.hasProperty(MultiblockHostBlock.ROLL)
                ? state.getValue(MultiblockHostBlock.ROLL) : 0;
    }

    protected boolean mirrored() {
        BlockState state = getBlockState();
        return state.hasProperty(MultiblockHostBlock.MIRRORED)
                && state.getValue(MultiblockHostBlock.MIRRORED);
    }

    public void refreshStructure() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (this.structure != null) {
            if (!this.structure.isFullyLoaded(this.level)) {
                return;
            }
            if (this.structure.stillValid(this.level)) {
                this.structure = this.structure.refreshPorts(this.level);
            } else {
                invalidateStructure();
            }
        } else {
            formStructure(null);
        }
        this.scanCountdown = getStructureCheckInterval();
        setChanged();
        syncToClient();
    }

    public boolean formStructure(@Nullable Player player) {
        if (this.level == null || this.level.isClientSide) {
            return false;
        }
        if (isFormed()) {
            return true;
        }
        var patternId = getPatternId();
        if (patternId == null) {
            return false;
        }
        MultiblockPattern pattern = MultiblockPatterns.layout(patternId);
        if (pattern == null) {
            return false;
        }
        Direction facing = facing();
        Direction forwards = MultiblockOrientation.patternForwards(facing);
        Direction up = MultiblockOrientation.up(facing, roll());
        MultiblockStructure matched = MultiblockStructure.match(
                this.level, this.worldPosition, pattern, forwards, up, mirrored());
        if (matched == null) {
            return false;
        }
        this.structure = matched;
        this.patternVersion = MultiblockPatterns.getVersion();
        this.structureCheckTick = getStructureCheckInterval();
        setChanged();
        syncToClient();
        return true;
    }

    public void invalidateStructure() {
        if (this.structure == null) {
            return;
        }
        this.structure = null;
        this.activeRecipe = null;
        this.progress = 0;
        this.maxProgress = 0;
        this.lastRecipeSearchVersion = -1;
        this.lastInputSignature = Integer.MIN_VALUE;
        setChanged();
        syncToClient();
    }

    public void onBlockRemoved() {
    }

    public boolean dismantle(Player player) {
        return false;
    }

    protected void serverTick(Level level) {
        if (level.isClientSide) {
            return;
        }
        if (this.structure != null) {
            if (!this.structure.isFullyLoaded(level)) {
                return;
            }
            if (--this.scanCountdown <= 0) {
                this.scanCountdown = getStructureCheckInterval();
                if (!this.structure.stillValid(level)) {
                    invalidateStructure();
                } else {
                    this.structure = this.structure.refreshPorts(level);
                }
            }
        } else if (--this.scanCountdown <= 0) {
            this.scanCountdown = getStructureCheckInterval();
            formStructure(null);
        }
        if (isFormed()) {
            tickRecipe(level);
        }
    }

    protected void tickRecipe(Level level) {
    }

    protected MultiblockRecipeInput createRecipeInput() {
        return new MultiblockRecipeInput(
                MultiblockRecipeMatcher.snapshotHandlers(getItemInputHandlers()),
                snapshotFluids(getFluidInputHandlers()));
    }

    private static List<net.neoforged.neoforge.fluids.FluidStack> snapshotFluids(List<IFluidHandler> handlers) {
        List<net.neoforged.neoforge.fluids.FluidStack> pool = new ArrayList<>();
        for (IFluidHandler handler : handlers) {
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                var stack = handler.getFluidInTank(tank);
                if (!stack.isEmpty()) {
                    pool.add(stack.copy());
                }
            }
        }
        return pool;
    }

    protected boolean startRecipe(MatchedMultiblockRecipe recipe) {
        if (!canOutput(recipe)) {
            return false;
        }
        this.activeRecipe = recipe;
        this.maxProgress = Math.max(1, recipe.processingTime());
        this.progress = 0;
        setChanged();
        syncToClient();
        return true;
    }

    protected boolean canOutput(MatchedMultiblockRecipe recipe) {
        return true;
    }

    protected List<IItemHandler> getItemInputHandlers() {
        return List.of();
    }

    protected List<IFluidHandler> getFluidInputHandlers() {
        return List.of();
    }

    protected List<IEnergyStorage> getEnergyInputHandlers() {
        return List.of();
    }

    public int getStoredInputEnergy() {
        long total = 0L;
        for (IEnergyStorage handler : getEnergyInputHandlers()) {
            total += handler.getEnergyStored();
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public int getInputEnergyCapacity() {
        long total = 0L;
        for (IEnergyStorage handler : getEnergyInputHandlers()) {
            total += handler.getMaxEnergyStored();
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    protected void syncToClient() {
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public @NotNull Component getDisplayName() {
        return Component.translatable(nameKey());
    }

    @Override
    public @NotNull Component getName() {
        return getDisplayName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, @NotNull Inventory inventory, @NotNull Player player) {
        return null;
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    protected void loadAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Controller")) {
            this.controllerSlot.deserializeNBT(registries, tag.getCompound("Controller"));
        }
    }

    @Override
    protected void saveAdditional(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Controller", this.controllerSlot.serializeNBT(registries));
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return this.controllerSlot.getStackInSlot(0).isEmpty();
    }

    @Override
    public @NotNull ItemStack getItem(int slot) {
        return this.controllerSlot.getStackInSlot(slot);
    }

    @Override
    public @NotNull ItemStack removeItem(int slot, int amount) {
        ItemStack stack = this.controllerSlot.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack split = stack.split(amount);
        this.controllerSlot.setStackInSlot(slot, stack);
        return split;
    }

    @Override
    public @NotNull ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = this.controllerSlot.getStackInSlot(slot);
        this.controllerSlot.setStackInSlot(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, @NotNull ItemStack stack) {
        this.controllerSlot.setStackInSlot(slot, stack);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return this.level != null
                && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D, this.worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.controllerSlot.setStackInSlot(0, ItemStack.EMPTY);
    }
}
