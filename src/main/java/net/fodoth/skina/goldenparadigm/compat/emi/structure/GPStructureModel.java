package net.fodoth.skina.goldenparadigm.compat.emi.structure;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;

import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureCandidates;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 结构在世界坐标里的布局，供预览渲染与材料统计共用。
 *
 * <p>不含任何界面类型：场景从它读方块，材料表从同一批格子统计，两者不会互相漂移。
 * 坐标从原点向东、向上、向南，与结构文件的轴一致。</p>
 */
public final class GPStructureModel {

    public record Cell(BlockPos pos, BlockState state, List<ItemStack> candidates) {
    }

    public record Ingredient(ItemStack display, int count) {
    }

    private final List<Cell> cells;
    private final BlockPos controller;
    private final int width;
    private final int height;
    private final int depth;
    private List<Cell> visibleCells;
    private List<Ingredient> ingredients;
    /** 玩家在预览里换过的位置；它们的方块在材料表里排最后。 */
    private final Set<BlockPos> chosen = new HashSet<>();
    /** 预览只看某一层时为 1 起始的层号；null 表示显示整个结构。 */
    @Nullable
    private Integer visibleLayer;

    /** 标签格默认画的机壳；具体选哪个由标签里第一个非端口成员决定。 */
    private static final TagKey<Block> PORTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("goldenparadigm", "multiblock/ports"));

    /** 燃煤发电机结构：匹配时仍接受能源仓以给出明确拒绝原因，但候选栏不把它列为可替换方块。 */
    private static final ResourceLocation COAL_GENERATOR =
            ResourceLocation.fromNamespaceAndPath("goldenparadigm", "coal_generator");

    private GPStructureModel(List<Cell> cells, BlockPos controller,
                             int width, int height, int depth) {
        this.cells = cells;
        this.controller = controller;
        this.width = width;
        this.height = height;
        this.depth = depth;
        refreshVisible();
    }

    /** 从外部多方块（如 ValkyrieLib）的格子直接建模型；控制器必须也在格子里。 */
    @Nullable
    public static GPStructureModel fromCells(List<Cell> cells, BlockPos controller,
                                             int width, int height, int depth) {
        if (cells.isEmpty()) {
            return null;
        }
        return new GPStructureModel(cells, controller, width, height, depth);
    }

    @Nullable
    public static GPStructureModel of(ResourceLocation structureId) {
        GPStructurePattern pattern = GPStructurePatterns.layout(structureId);
        if (pattern == null) {
            return null;
        }
        List<Cell> cells = new ArrayList<>();
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        continue;
                    }
                    BlockState state = resolve(pattern.keyAt(symbol), pattern.stateAt(symbol));
                    if (state == null) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(column, layer, row);
                    // NBT 直出结构的列已经换算到匹配器的右手系，交给统一映射即可；
                    // 状态则在预览里整体转 180°（见 reorientForPreview）。没有声明 state
                    // 的方块也必须走旋转，否则竖直柱子会被“面向镜头”的启发式转平。
                    BlockState drawn = pattern.nbtDirect() || pattern.stateAt(symbol) != null
                            ? GPStructureBuilder.reorientForPreview(state, pattern)
                            : faceCamera(state);
                    cells.add(new Cell(pos, drawn,
                            candidates(structureId, pattern.keyAt(symbol))));
                }
            }
        }
        if (cells.isEmpty()) {
            return null;
        }
        GPStructureMaster master = pattern.master();
        BlockPos masterPos = new BlockPos(master.column(), master.layer(), master.row());
        return new GPStructureModel(cells, masterPos,
                pattern.width(), pattern.height(), pattern.depth());
    }

    private static List<Ingredient> tally(List<Cell> cells, BlockPos controller,
                                          Set<BlockPos> chosen) {
        Map<Block, Integer> counted = new LinkedHashMap<>();
        for (Cell cell : cells) {
            counted.merge(cell.state().getBlock(), 1, Integer::sum);
        }
        Block master = null;
        Set<Block> chosenBlocks = new HashSet<>();
        for (Cell cell : cells) {
            if (cell.pos().equals(controller)) {
                master = cell.state().getBlock();
            }
            if (chosen.contains(cell.pos())) {
                chosenBlocks.add(cell.state().getBlock());
            }
        }
        List<Map.Entry<Block, Integer>> entries = new ArrayList<>(counted.entrySet());
        Block masterBlock = master;
        entries.sort(Comparator
                // 主机最前
                .comparing((Map.Entry<Block, Integer> entry) -> !entry.getKey().equals(masterBlock))
                // 自选的仓室最后
                .thenComparing(entry -> chosenBlocks.contains(entry.getKey()))
                // 其余按数量降序
                .thenComparing(entry -> -entry.getValue()));
        List<Ingredient> ingredients = new ArrayList<>(entries.size());
        for (Map.Entry<Block, Integer> entry : entries) {
            ingredients.add(new Ingredient(new ItemStack(entry.getKey()), entry.getValue()));
        }
        return List.copyOf(ingredients);
    }

    /** 只允许换成这个位置本来接受的方块，否则画出来的结构根本不成型。 */
    public boolean replace(BlockPos pos, Block block) {
        for (int index = 0; index < this.cells.size(); index++) {
            Cell cell = this.cells.get(index);
            if (!cell.pos().equals(pos) || cell.state().getBlock() == block) {
                continue;
            }
            boolean allowed = cell.candidates().stream()
                    .anyMatch(stack -> stack.getItem() instanceof BlockItem item
                            && item.getBlock() == block);
            if (!allowed) {
                return false;
            }
            this.cells.set(index, new Cell(pos,
                    replacedState(cell.state(), block.defaultBlockState()),
                    cell.candidates()));
            this.chosen.add(pos);
            refreshVisible();
            return true;
        }
        return false;
    }

    /** 预览只显示从下往上第 {@code layer} 层（1 起始）；null 恢复整个结构。 */
    public void setVisibleLayer(@Nullable Integer layer) {
        Integer next = layer == null || layer < 1 || layer > this.height ? null : layer;
        if (Objects.equals(next, this.visibleLayer)) {
            return;
        }
        this.visibleLayer = next;
        refreshVisible();
    }

    @Nullable
    public Integer visibleLayer() {
        return this.visibleLayer;
    }

    private void refreshVisible() {
        if (this.visibleLayer == null) {
            this.visibleCells = this.cells;
        } else {
            int layerY = this.visibleLayer - 1;
            List<Cell> filtered = new ArrayList<>();
            for (Cell cell : this.cells) {
                if (cell.pos().getY() == layerY) {
                    filtered.add(cell);
                }
            }
            this.visibleCells = filtered;
        }
        this.ingredients = tally(this.visibleCells, this.controller, this.chosen);
    }

    /** 当前可见（整机或某一层）的格子。 */
    public List<Cell> cells() {
        return this.visibleCells;
    }

    /** 整机的全部格子，不受层过滤影响；用于 CTM 邻居判定与候选查询。 */
    public List<Cell> allCells() {
        return this.cells;
    }

    public BlockPos controller() {
        return this.controller;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public int depth() {
        return this.depth;
    }

    public List<Ingredient> ingredients() {
        return this.ingredients;
    }

    public List<ItemStack> candidatesAt(BlockPos pos) {
        for (Cell cell : this.cells) {
            if (cell.pos().equals(pos)) {
                return cell.candidates();
            }
        }
        return List.of();
    }

    private static List<ItemStack> candidates(ResourceLocation structureId,
                                              @Nullable String key) {
        List<ItemStack> stacks = GPStructureCandidates.forKey(key);
        if (!COAL_GENERATOR.equals(structureId)) {
            return stacks;
        }
        List<ItemStack> filtered = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            if (stack.getItem() instanceof BlockItem item
                    && item.getBlock() instanceof AbstractGPPortBlock port
                    && port.kind() == GPPortKind.ENERGY
                    && port.mode() == GPPortMode.INPUT) {
                continue;
            }
            filtered.add(stack);
        }
        return List.copyOf(filtered);
    }

    @Nullable
    private static BlockState resolve(@Nullable String key, @Nullable String declared) {
        if (key == null) {
            return null;
        }
        if (key.startsWith("#")) {
            // 标签里同时有端口与真正机壳；取第一个非端口成员，AP/VC 才能分别显示 PP/铝。
            BlockState base = firstTagMember(key);
            return base == null ? null : GPStructureBuilder.applyDeclaredState(declared, base.getBlock());
        }
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.BLOCK.getOptional(id)
                .map(block -> GPStructureBuilder.applyDeclaredState(declared, block))
                .orElse(null);
    }

    /** 没有声明朝向的方块统一面向镜头；预览的机器正面固定朝南。 */
    private static BlockState faceCamera(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty facing && facing.getName().equals("facing")) {
                return state.setValue(facing, Direction.SOUTH);
            }
        }
        return state;
    }

    /**
     * 预览里换方块时保留原格上同名的方块状态（朝向、半砖、形状、含水等）。
     *
     * <p>例如把普通铜楼梯换成氧化变种，朝向不能退回默认再被镜头发词覆盖；只有原格
     * 本来就没有朝向属性（如机壳换成端口）时，才交给 {@link #faceCamera} 统一面向镜头。</p>
     *
     * <p>端口的 {@code casing} 决定机壳贴图，代表的是当前等级，不能从上一格复制；否则同一
     * 端口家族里换成别的等级时，新方块仍会按第一个端口的机壳显示，看起来没有变化。</p>
     */
    private static BlockState replacedState(BlockState previous, BlockState target) {
        StateDefinition<Block, BlockState> definition = target.getBlock().getStateDefinition();
        StateDefinition<Block, BlockState> oldDefinition = previous.getBlock().getStateDefinition();
        BlockState result = target;
        for (Property<?> property : definition.getProperties()) {
            if (property == AbstractGPPortBlock.CASING) {
                continue;
            }
            Property<?> old = oldDefinition.getProperty(property.getName());
            if (old != null && previous.hasProperty(old)) {
                result = copyProperty(result, previous, property, old);
            }
        }
        boolean hadFacing = oldDefinition.getProperty("facing") != null;
        return hadFacing ? result : faceCamera(result);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copyProperty(BlockState target, BlockState source,
                                           Property<?> property, Property<?> old) {
        Object value = source.getValue((Property) old);
        if (property.getPossibleValues().contains(value)) {
            return target.setValue((Property) property, (Comparable) value);
        }
        return target;
    }

    @Nullable
    private static BlockState firstTagMember(String key) {
        ResourceLocation tagId = ResourceLocation.tryParse(key.substring(1));
        if (tagId == null) {
            return null;
        }
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, tagId);
        return BuiltInRegistries.BLOCK.getTag(tag)
                .flatMap(holders -> holders.stream()
                        .map(holder -> holder.value())
                        .filter(block -> !block.defaultBlockState().is(PORTS))
                        .findFirst())
                .map(Block::defaultBlockState)
                .orElse(null);
    }
}
