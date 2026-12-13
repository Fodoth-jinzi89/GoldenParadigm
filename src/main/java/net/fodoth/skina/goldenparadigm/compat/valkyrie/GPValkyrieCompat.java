package net.fodoth.skina.goldenparadigm.compat.valkyrie;

import com.valoryk.environmental.lunar.base.structure.ETLLayout;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT1;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT2;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT3;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT4;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT5;
import com.valoryk.environmental.lunar.m_multiblocks.m_lunar_array.tile.cont.TileContLunarT6;
import com.valoryk.envirotech.m_voidminer.MVoidMiner;
import com.valoryk.vlib.core.util.math.XYZOrientation;
import com.valoryk.vlib.multiblock.Structure;
import com.valoryk.vlib.multiblock.StructureMap;
import com.valoryk.vlib.multiblock.component.Component;
import com.valoryk.vlib.multiblock.component.ComponentLayoutList;
import com.valoryk.vlib.multiblock.obj.tile.IController;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/** ValkyrieLib 结构到本模组投影/结构页的适配。 */
final class GPValkyrieCompat {

    record Cell(BlockPos pos, BlockState state, Component component, ItemStack item) {
    }

    private GPValkyrieCompat() {
    }

    static boolean isController(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof IController;
    }

    static List<Cell> cells(Level level, IController controller) {
        Structure structure = controller.getStructure();
        if (structure == null) {
            return List.of();
        }
        XYZOrientation orientation = controller.getOrientation();
        BlockState controllerState = level.getBlockState(controller.getPosition());
        boolean hasFacing = controllerState.getBlock().getStateDefinition()
                .getProperty("facing") != null;
        // 未成型且控制器带 facing 时，方块朝向才是玩家刚转到的方向；
        // 月亮能这种没有 facing 的控制器则优先用控制器自己的朝向。
        if (!controller.isFormed() && hasFacing || orientation == null) {
            orientation = orientationFor(controllerState, structure);
        }
        BlockPos origin = controller.getPosition();
        List<Cell> cells = new ArrayList<>();
        for (Component component : structure.getComponents()) {
            ItemStack item = component.getPlacementItem();
            BlockState base = blockState(item);
            if (base == null) {
                continue;
            }
            BlockState state = validate(component, base, orientation);
            ComponentLayoutList layout = structure.getLayoutList(component);
            for (BlockPos pos : layout.getAllRotated(origin, orientation)) {
                cells.add(new Cell(pos, state, component, item.copy()));
            }
        }
        return cells;
    }

    static boolean satisfied(Level level, Cell cell) {
        BlockState world = level.getBlockState(cell.pos());
        if (world.getBlock() == cell.state().getBlock()) {
            return true;
        }
        try {
            return cell.component().isValid(new ItemStack(world.getBlock()));
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean build(Level level, Player player, IController controller) {
        if (level.isClientSide) {
            return false;
        }
        boolean creative = player.getAbilities().instabuild;
        int placed = 0;
        for (Cell cell : cells(level, controller)) {
            if (satisfied(level, cell)) {
                continue;
            }
            if (!level.getBlockState(cell.pos()).canBeReplaced()) {
                continue;
            }
            if (!creative && !consume(player, cell.item())) {
                continue;
            }
            level.setBlock(cell.pos(), cell.state(), Block.UPDATE_ALL);
            placed++;
        }
        if (!creative && placed > 0) {
            player.getInventory().setChanged();
        }
        return placed > 0;
    }

    @Nullable
    static GPStructureModel model(Structure structure, XYZOrientation orientation,
                                  BlockState controllerState, ItemStack controllerItem) {
        if (structure == null) {
            return null;
        }
        Map<BlockPos, GPStructureModel.Cell> cells = new LinkedHashMap<>();
        Map<Component, List<ItemStack>> candidateCache = new LinkedHashMap<>();
        for (Component component : structure.getComponents()) {
            ItemStack item = component.getPlacementItem();
            BlockState base = blockState(item);
            if (base == null) {
                continue;
            }
            BlockState state = validate(component, base, orientation);
            List<ItemStack> candidates = candidateCache.computeIfAbsent(component,
                    GPValkyrieCompat::candidates);
            ComponentLayoutList layout = structure.getLayoutList(component);
            for (BlockPos pos : layout.getAllRotated(BlockPos.ZERO, orientation)) {
                cells.put(pos, new GPStructureModel.Cell(pos, state, candidates));
            }
        }
        cells.put(BlockPos.ZERO, new GPStructureModel.Cell(BlockPos.ZERO, controllerState,
                controllerItem.isEmpty() ? List.of() : List.of(controllerItem.copy())));

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : cells.keySet()) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        List<GPStructureModel.Cell> shifted = new ArrayList<>(cells.size());
        for (GPStructureModel.Cell cell : cells.values()) {
            BlockPos pos = cell.pos().offset(-minX, -minY, -minZ);
            shifted.add(new GPStructureModel.Cell(pos, cell.state(), cell.candidates()));
        }
        BlockPos controller = new BlockPos(-minX, -minY, -minZ);
        return GPStructureModel.fromCells(shifted, controller,
                maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
    }

    static List<GPStructurePageSource> pageSources() {
        List<GPStructurePageSource> sources = new ArrayList<>();
        if (ModList.get().isLoaded("envirotech")) {
            StructureMap map = MVoidMiner.getStructureList();
            if (map != null) {
                for (int tier = 1; tier <= VoidMinerSource.CONTROLLERS.size(); tier++) {
                    Block controller = VoidMinerSource.CONTROLLERS.get(tier - 1);
                    if (controller != null) {
                        sources.add(new VoidMinerSource(map, tier, controller));
                    }
                }
            }
        }
        if (ModList.get().isLoaded("etlunar")) {
            for (int tier = 1; tier <= LunarSource.LAYOUTS.size(); tier++) {
                Block controller = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(
                        "etlunar", "lunar_cont_" + tier));
                if (!controller.defaultBlockState().isAir()) {
                    sources.add(new LunarSource(tier, LunarSource.LAYOUTS.get(tier - 1),
                            controller));
                }
            }
        }
        return sources;
    }

    @Nullable
    private static BlockState blockState(ItemStack item) {
        return item.getItem() instanceof BlockItem blockItem
                ? blockItem.getBlock().defaultBlockState() : null;
    }

    private static BlockState validate(Component component, BlockState base,
                                       XYZOrientation orientation) {
        try {
            return component.validateState(base, orientation);
        } catch (Throwable ignored) {
            return base;
        }
    }

    /** 结构页候选栏列出该部件接受的全部方块，而不只是默认摆放物。 */
    private static List<ItemStack> candidates(Component component) {
        return CANDIDATE_CACHE.computeIfAbsent(component, GPValkyrieCompat::collectCandidates);
    }

    private static final Map<Component, List<ItemStack>> CANDIDATE_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static List<ItemStack> collectCandidates(Component component) {
        List<ItemStack> result = new ArrayList<>();
        Set<net.minecraft.world.item.Item> seen = new LinkedHashSet<>();
        ItemStack preferred = component.getPlacementItem();
        if (preferred.getItem() instanceof BlockItem && seen.add(preferred.getItem())) {
            result.add(preferred.copy());
        }
        for (Block block : BuiltInRegistries.BLOCK) {
            net.minecraft.world.item.Item item = block.asItem();
            if (item == net.minecraft.world.item.Items.AIR || !seen.add(item)) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            try {
                if (component.isValid(stack)) {
                    result.add(stack);
                }
            } catch (Throwable ignored) {
                // 某些部件对非结构方块会抛异常，直接跳过。
            }
        }
        return List.copyOf(result);
    }

    private static boolean consume(Player player, ItemStack wanted) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !stack.is(wanted.getItem())) {
                continue;
            }
            stack.shrink(1);
            return true;
        }
        return false;
    }

    private static XYZOrientation firstOrientation(Structure structure) {
        List<XYZOrientation> valid = structure.getValidOrientations();
        return valid.isEmpty() ? XYZOrientation.PXPYPZ : valid.getFirst();
    }

    /** 控制器的 facing 决定结构往哪边伸；没有 facing 时退回结构的第一个合法朝向。 */
    private static XYZOrientation orientationFor(BlockState state, Structure structure) {
        if (state.getBlock().getStateDefinition().getProperty("facing")
                instanceof net.minecraft.world.level.block.state.properties.DirectionProperty facing) {
            List<XYZOrientation> orientations = XYZOrientation.getWithForwardAs(state.getValue(facing));
            if (!orientations.isEmpty()) {
                return orientations.getFirst();
            }
        }
        return firstOrientation(structure);
    }

    private static ItemStack item(Block block) {
        return block == null ? ItemStack.EMPTY : new ItemStack(block);
    }

    /** 页面上的主机姿态：结构按朝上算让地板向下，主机模型本身朝下。 */
    private static BlockState pageState(Block block, @Nullable net.minecraft.core.Direction facing) {
        BlockState state = block.defaultBlockState();
        if (facing != null && state.getBlock().getStateDefinition().getProperty("facing")
                instanceof net.minecraft.world.level.block.state.properties.DirectionProperty property) {
            return state.setValue(property, facing);
        }
        return state;
    }

    private static final class VoidMinerSource implements GPStructurePageSource {
        private static final List<Block> CONTROLLERS = List.of(
                MVoidMiner.LITHERITE_VOID_MINER_CCU,
                MVoidMiner.ERODIUM_VOID_MINER_CCU,
                MVoidMiner.KYRONITE_VOID_MINER_CCU,
                MVoidMiner.PLADIUM_VOID_MINER_CCU,
                MVoidMiner.IONITE_VOID_MINER_CCU,
                MVoidMiner.AETHIUM_VOID_MINER_CCU,
                MVoidMiner.NANORITE_VOID_MINER_CCU,
                MVoidMiner.XEROTHIUM_VOID_MINER_CCU);

        private final StructureMap map;
        private final int tier;
        private final Block controller;

        private VoidMinerSource(StructureMap map, int tier, Block controller) {
            this.map = map;
            this.tier = tier;
            this.controller = controller;
        }

        @Override
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "structure/void_miner_" + this.tier);
        }

        @Override
        public int tierCount() {
            return 1;
        }

        @Override
        public @Nullable GPStructureModel model(int tier) {
            Structure structure = this.map.getStructure(this.tier);
            if (tier != 1 || structure == null) {
                return null;
            }
            // 结构朝向让地板向下；主机模型翻到朝下，避免主机上下颠倒。
            BlockState structureState = pageState(this.controller, net.minecraft.core.Direction.UP);
            BlockState displayState = pageState(this.controller, net.minecraft.core.Direction.DOWN);
            return GPValkyrieCompat.model(structure, orientationFor(structureState, structure),
                    displayState, item(this.controller));
        }

        @Override
        public String titleKey() {
            return "gui.goldenparadigm.structure.void_miner_" + this.tier;
        }

        @Override
        public boolean flatCandidates() {
            return true;
        }

        @Override
        public List<ItemStack> catalysts() {
            return List.of(item(this.controller));
        }
    }

    private static final class LunarSource implements GPStructurePageSource {
        private static final List<ETLLayout> LAYOUTS = List.of(
                TileContLunarT1.STRUCTURE, TileContLunarT2.STRUCTURE,
                TileContLunarT3.STRUCTURE, TileContLunarT4.STRUCTURE,
                TileContLunarT5.STRUCTURE, TileContLunarT6.STRUCTURE);

        private final int tier;
        private final ETLLayout layout;
        private final Block controller;

        private LunarSource(int tier, ETLLayout layout, Block controller) {
            this.tier = tier;
            this.layout = layout;
            this.controller = controller;
        }

        @Override
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "structure/lunar_array_" + this.tier);
        }

        @Override
        public int tierCount() {
            return 1;
        }

        @Override
        public @Nullable GPStructureModel model(int tier) {
            Structure structure = this.layout.getStructureMap().getStructure(1);
            if (tier != 1 || structure == null) {
                return null;
            }
            // 月亮能数组是水平方阵，页面固定用水平朝向，地板才在下面。
            return GPValkyrieCompat.model(structure, XYZOrientation.PXPYPZ,
                    this.controller.defaultBlockState(), item(this.controller));
        }

        @Override
        public String titleKey() {
            return "gui.goldenparadigm.structure.lunar_array_" + this.tier;
        }

        @Override
        public boolean flatCandidates() {
            return true;
        }

        @Override
        public List<ItemStack> catalysts() {
            return List.of(item(this.controller));
        }
    }
}
