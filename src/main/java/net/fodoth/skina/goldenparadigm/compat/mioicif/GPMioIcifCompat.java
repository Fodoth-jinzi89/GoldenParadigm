package net.fodoth.skina.goldenparadigm.compat.mioicif;

import com.miophas.singularity_iteration.common.builder.Blueprint;
import com.miophas.singularity_iteration.core.api.multiblock.StructureBlueprint;
import com.miophas.singularity_iteration.core.api.multiblock.StructureBlueprint.BlockRef;
import com.miophas.singularity_iteration.core.api.multiblock.StructureBlueprint.Key;
import com.miophas.singularity_iteration.core.api.multiblock.StructureBlueprint.Placement;
import com.miophas.singularity_iteration.core.api.multiblock.StructureBlueprintRegistry;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Singularity Iteration 的 {@code StructureBlueprint} 与本模组投影/结构页的适配。
 *
 * <p>蓝图以控制器朝北（或蓝图自己声明的朝向）书写。这里不复制任何结构数据，投影与建造
 * 都直接读对方注册表，并按照控制器当前的 {@code facing} 把整机绕 Y 轴旋转过去。</p>
 */
final class GPMioIcifCompat {

    private static final String MODID = "mio_icif";
    /** 高炉与发酵机按需求保持不支持。 */
    private static final ResourceLocation BLAST_FURNACE =
            ResourceLocation.fromNamespaceAndPath(MODID, "blast_furnace");
    private static final ResourceLocation FERMENTER =
            ResourceLocation.fromNamespaceAndPath(MODID, "fermenter");
    private static final ResourceLocation NUCLEAR_REACTOR =
            ResourceLocation.fromNamespaceAndPath(MODID, "nuclear_reactor");
    private static final ResourceLocation FLUID_REACTOR =
            ResourceLocation.fromNamespaceAndPath(MODID, "fluid_reactor");
    private static final ResourceLocation FUSION_REACTOR =
            ResourceLocation.fromNamespaceAndPath(MODID, "fusion_reactor");
    private static final ResourceLocation STEAM_REACTOR =
            ResourceLocation.fromNamespaceAndPath(MODID, "steam_reactor");
    private static final ResourceLocation STEAM_TUNNEL =
            ResourceLocation.fromNamespaceAndPath(MODID, "steam_tunnel");
    private static final ResourceLocation GESU =
            ResourceLocation.fromNamespaceAndPath(MODID, "gesu");
    private static final String[] FACING_PROPERTIES = {"facing", "horizontal_facing"};

    private static volatile List<StructureBlueprint> blueprints = List.of();

    private GPMioIcifCompat() {
    }

    static boolean isController(Level level, BlockPos pos) {
        return blueprintAt(level.getBlockState(pos)) != null;
    }

    static List<GPMioIcifBridge.GPGhostCell> ghostCells(Level level, BlockPos pos) {
        StructureBlueprint blueprint = blueprintAt(level.getBlockState(pos));
        if (blueprint == null) {
            return List.of();
        }
        BlockPos localController = blueprint.controllerPos();
        if (localController == null) {
            return List.of();
        }

        Rotation rotation = rotationFor(blueprint, level.getBlockState(pos));
        BlockPos origin = origin(pos, localController, rotation);
        List<GPMioIcifBridge.GPGhostCell> ghosts = new ArrayList<>();
        for (Placement placement : blueprint.placements()) {
            if (placement.pos().equals(localController)) {
                continue;
            }
            List<BlockState> states = states(placement);
            if (states.isEmpty()) {
                continue;
            }
            BlockPos target = worldPos(origin, placement.pos(), rotation);
            if (!level.isLoaded(target) || satisfied(level.getBlockState(target), states)) {
                continue;
            }
            ghosts.add(new GPMioIcifBridge.GPGhostCell(target,
                    rotateState(states.getFirst(), rotation)));
        }
        return ghosts;
    }

    static boolean build(Level level, Player player, BlockPos pos) {
        if (level.isClientSide) {
            return false;
        }
        BlockState controllerState = level.getBlockState(pos);
        StructureBlueprint blueprint = blueprintAt(controllerState);
        if (blueprint == null) {
            return false;
        }
        BlockPos localController = blueprint.controllerPos();
        if (localController == null) {
            return false;
        }

        Rotation rotation = rotationFor(blueprint, controllerState);
        BlockPos origin = origin(pos, localController, rotation);
        boolean creative = player.getAbilities().instabuild;
        int placed = 0;
        Map<Character, Integer> occurrences = new HashMap<>();
        for (Placement placement : blueprint.placements()) {
            if (placement.pos().equals(localController)) {
                continue;
            }
            List<BlockState> states = states(placement);
            if (states.isEmpty()) {
                continue;
            }
            char symbol = placement.key().symbol();
            int occurrence = occurrences.merge(symbol, 1, Integer::sum) - 1;
            // 聚变的端口格：候选各来一个，超出的统一放到最后的室壁方块。
            BlockState chosen = blueprint.id().equals(FUSION_REACTOR) && states.size() > 1
                    ? states.get(Math.min(occurrence, states.size() - 1))
                    : states.get(occurrence % states.size());
            chosen = rotateState(chosen, rotation);
            BlockPos target = worldPos(origin, placement.pos(), rotation);
            if (!level.isLoaded(target)) {
                continue;
            }
            BlockState existing = level.getBlockState(target);
            if (satisfied(existing, states) || !existing.canBeReplaced()) {
                continue;
            }
            if (!creative && !consume(player, chosen.getBlock())) {
                continue;
            }
            level.setBlock(target, chosen, Block.UPDATE_ALL);
            placed++;
        }
        if (!creative && placed > 0) {
            player.getInventory().setChanged();
        }
        return placed > 0;
    }

    static boolean rotate(Level level, BlockPos pos, Direction clickedFace) {
        BlockState state = level.getBlockState(pos);
        if (blueprintAt(state) == null) {
            return false;
        }
        DirectionProperty property = facingProperty(state);
        if (property == null) {
            return false;
        }
        Direction current = state.getValue(property);
        Direction target = clickedFace != null && clickedFace.getAxis().isHorizontal()
                && clickedFace != current ? clickedFace : current.getClockWise();
        if (!property.getPossibleValues().contains(target)) {
            return false;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(property, target), Block.UPDATE_ALL);
        }
        return true;
    }

    static List<GPStructurePageSource> pageSources() {
        List<GPStructurePageSource> sources = new ArrayList<>();
        for (StructureBlueprint blueprint : blueprints()) {
            if (blueprint.id().equals(FLUID_REACTOR)) {
                // 流体反应堆并入普通核反应堆页，作为 2 级结构。
                continue;
            }
            List<StructureBlueprint> tiers = new ArrayList<>();
            tiers.add(blueprint);
            if (blueprint.id().equals(NUCLEAR_REACTOR)) {
                for (StructureBlueprint other : blueprints()) {
                    if (other.id().equals(FLUID_REACTOR)) {
                        tiers.add(other);
                        break;
                    }
                }
            }
            if (!controllerItems(tiers.getFirst()).isEmpty()) {
                sources.add(new MioSource(tiers));
            }
        }
        return sources;
    }

    @Nullable
    static GPStructureModel model(StructureBlueprint blueprint) {
        List<Placement> placements = blueprint.placements();
        if (placements.isEmpty()) {
            return null;
        }
        Rotation preview = previewRotation(blueprint);
        Map<Character, Integer> occurrences = new HashMap<>();
        List<GPStructureModel.Cell> placed = new ArrayList<>();
        for (Placement placement : placements) {
            List<BlockState> states = states(placement);
            if (states.isEmpty()) {
                continue;
            }
            BlockState state = defaultState(blueprint, placement, states, occurrences);
            BlockPos pos = preview == Rotation.NONE
                    ? placement.pos() : transform(placement.pos(), preview);
            if (preview != Rotation.NONE) {
                state = rotateState(state, preview);
            }
            placed.add(new GPStructureModel.Cell(pos, state, candidates(states)));
        }
        if (placed.isEmpty()) {
            return null;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (GPStructureModel.Cell cell : placed) {
            BlockPos pos = cell.pos();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        List<GPStructureModel.Cell> cells = new ArrayList<>(placed.size());
        for (GPStructureModel.Cell cell : placed) {
            cells.add(new GPStructureModel.Cell(
                    cell.pos().offset(-minX, -minY, -minZ), cell.state(), cell.candidates()));
        }
        BlockPos controller = blueprint.controllerPos();
        if (controller == null) {
            return null;
        }
        if (preview != Rotation.NONE) {
            controller = transform(controller, preview);
        }
        return GPStructureModel.fromCells(cells,
                controller.offset(-minX, -minY, -minZ),
                maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
    }

    /** 预览页专用的朝向修正：蒸汽隧道转 90°，GESU 再转 180° 让主机面向左下。 */
    private static Rotation previewRotation(StructureBlueprint blueprint) {
        if (blueprint.id().equals(STEAM_TUNNEL)) {
            return Rotation.CLOCKWISE_90;
        }
        if (blueprint.id().equals(GESU)) {
            return Rotation.CLOCKWISE_180;
        }
        return Rotation.NONE;
    }

    /**
     * 预览里的默认方块状态。
     *
     * <p>聚变反应堆的端口格有多套候选；默认从第一套开始每种各放一个，候选用完后
     * 统一落到最后一个候选（真空室壁），这样材料表不会显示 9 个能量端口。</p>
     */
    private static BlockState defaultState(StructureBlueprint blueprint, Placement placement,
                                           List<BlockState> states,
                                           Map<Character, Integer> occurrences) {
        if (!blueprint.id().equals(FUSION_REACTOR) || states.size() <= 1) {
            return states.getFirst();
        }
        int occurrence = occurrences.merge(placement.key().symbol(), 1, Integer::sum) - 1;
        return states.get(Math.min(occurrence, states.size() - 1));
    }

    private static String previewTitleKey(StructureBlueprint blueprint) {
        if (blueprint.id().equals(NUCLEAR_REACTOR)) {
            return "gui.goldenparadigm.structure.mio_nuclear_reactor";
        }
        if (blueprint.id().equals(FUSION_REACTOR)) {
            return "gui.goldenparadigm.structure.mio_fusion_reactor";
        }
        if (blueprint.id().equals(STEAM_REACTOR)) {
            return "gui.goldenparadigm.structure.mio_steam_reactor";
        }
        if (blueprint.id().equals(STEAM_TUNNEL)) {
            return "gui.goldenparadigm.structure.mio_steam_tunnel";
        }
        return blueprint.titleKey();
    }

    private static List<StructureBlueprint> blueprints() {
        List<StructureBlueprint> cached = blueprints;
        if (!cached.isEmpty()) {
            return cached;
        }
        List<StructureBlueprint> found = new ArrayList<>();
        for (StructureBlueprint blueprint : StructureBlueprintRegistry.all()) {
            if (blueprint.id().equals(BLAST_FURNACE)
                    || blueprint.id().equals(FERMENTER)
                    || blueprint.controller() == null
                    || blueprint.placements().isEmpty()) {
                continue;
            }
            found.add(blueprint);
        }
        cached = List.copyOf(found);
        blueprints = cached;
        return cached;
    }

    @Nullable
    private static StructureBlueprint blueprintAt(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (StructureBlueprint blueprint : blueprints()) {
            Key key = blueprint.controller();
            if (key == null) {
                continue;
            }
            for (BlockRef ref : key.blocks()) {
                if (ref.block().equals(id)) {
                    return blueprint;
                }
            }
        }
        return null;
    }

    private static Rotation rotationFor(StructureBlueprint blueprint, BlockState state) {
        Key key = blueprint.controller();
        if (key == null || key.blocks().isEmpty()) {
            return Rotation.NONE;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        BlockRef ref = key.blocks().getFirst();
        for (BlockRef candidate : key.blocks()) {
            if (candidate.block().equals(id)) {
                ref = candidate;
                break;
            }
        }

        String propertyName = null;
        for (String name : FACING_PROPERTIES) {
            if (ref.properties().containsKey(name)) {
                propertyName = name;
                break;
            }
        }
        if (propertyName == null) {
            return Rotation.NONE;
        }
        Direction canonical = Direction.byName(ref.properties().get(propertyName));
        Direction actual = direction(state, propertyName);
        if (canonical == null || actual == null
                || canonical.getAxis().isVertical() || actual.getAxis().isVertical()) {
            return Rotation.NONE;
        }
        int steps = Math.floorMod(actual.get2DDataValue() - canonical.get2DDataValue(), 4);
        return switch (steps) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    @Nullable
    private static Direction direction(BlockState state, String preferred) {
        DirectionProperty property = propertyNamed(state, preferred);
        if (property == null) {
            for (String name : FACING_PROPERTIES) {
                property = propertyNamed(state, name);
                if (property != null) {
                    break;
                }
            }
        }
        return property == null ? null : state.getValue(property);
    }

    @Nullable
    private static DirectionProperty facingProperty(BlockState state) {
        for (String name : FACING_PROPERTIES) {
            DirectionProperty property = propertyNamed(state, name);
            if (property != null) {
                return property;
            }
        }
        return null;
    }

    @Nullable
    private static DirectionProperty propertyNamed(BlockState state, String name) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        return property instanceof DirectionProperty facing && state.hasProperty(facing)
                ? facing : null;
    }

    private static BlockPos origin(BlockPos controller, BlockPos localController,
                                   Rotation rotation) {
        return controller.subtract(transform(localController, rotation));
    }

    private static BlockPos worldPos(BlockPos origin, BlockPos local, Rotation rotation) {
        return origin.offset(transform(local, rotation));
    }

    private static BlockPos transform(BlockPos pos, Rotation rotation) {
        return StructureTemplate.transform(pos, Mirror.NONE, rotation, BlockPos.ZERO);
    }

    private static BlockState rotateState(BlockState state, Rotation rotation) {
        return Blueprint.turn(state, rotation, Mirror.NONE);
    }

    private static List<BlockState> states(Placement placement) {
        List<BlockState> states = new ArrayList<>();
        for (BlockRef ref : placement.key().blocks()) {
            BlockState state = ref.resolve();
            if (state != null && !state.isAir()) {
                states.add(state);
            }
        }
        return states;
    }

    private static List<ItemStack> candidates(List<BlockState> states) {
        List<ItemStack> items = new ArrayList<>();
        Set<Block> seen = new HashSet<>();
        for (BlockState state : states) {
            if (seen.add(state.getBlock())) {
                ItemStack item = new ItemStack(state.getBlock());
                if (!item.isEmpty()) {
                    items.add(item);
                }
            }
        }
        return items;
    }

    private static boolean satisfied(BlockState existing, List<BlockState> states) {
        for (BlockState state : states) {
            if (existing.getBlock() == state.getBlock()) {
                return true;
            }
        }
        return false;
    }

    private static boolean consume(Player player, Block block) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() != block) {
                continue;
            }
            stack.shrink(1);
            return true;
        }
        return false;
    }

    private static List<ItemStack> controllerItems(StructureBlueprint blueprint) {
        Key key = blueprint.controller();
        if (key == null) {
            return List.of();
        }
        List<ItemStack> items = new ArrayList<>();
        Set<Block> seen = new HashSet<>();
        for (BlockRef ref : key.blocks()) {
            builtInBlock(ref.block()).ifPresent(block -> {
                if (seen.add(block)) {
                    ItemStack item = new ItemStack(block);
                    if (!item.isEmpty()) {
                        items.add(item);
                    }
                }
            });
        }
        return items;
    }

    private static java.util.Optional<Block> builtInBlock(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.getOptional(id);
    }

    private static final class MioSource implements GPStructurePageSource {

        private final List<StructureBlueprint> tiers;
        private final String titleKey;
        private final List<ItemStack> catalysts;

        private MioSource(List<StructureBlueprint> tiers) {
            this.tiers = List.copyOf(tiers);
            this.titleKey = previewTitleKey(this.tiers.getFirst());
            List<ItemStack> items = new ArrayList<>();
            Set<Block> seen = new HashSet<>();
            for (StructureBlueprint blueprint : this.tiers) {
                for (ItemStack item : controllerItems(blueprint)) {
                    if (item.getItem() instanceof BlockItem blockItem
                            && seen.add(blockItem.getBlock())) {
                        items.add(item);
                    }
                }
            }
            this.catalysts = List.copyOf(items);
        }

        @Override
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                    "structure/mio_" + this.tiers.getFirst().id().getPath());
        }

        @Override
        public int tierCount() {
            return this.tiers.size();
        }

        @Override
        public @Nullable GPStructureModel model(int tier) {
            int index = Math.max(0, Math.min(tier, this.tiers.size()) - 1);
            return GPMioIcifCompat.model(this.tiers.get(index));
        }

        @Override
        public String titleKey() {
            return this.titleKey;
        }

        @Override
        public List<ItemStack> catalysts() {
            return this.catalysts;
        }

        @Override
        public boolean flatCandidates() {
            return true;
        }
    }
}
