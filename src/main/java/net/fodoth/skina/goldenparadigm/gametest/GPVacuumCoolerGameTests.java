package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 真空冷冻机二级结构的形状回归测试。
 *
 * <p>结构文件直接由 {@code structure/vc_2.nbt} 抄出，因此这里把 NBT 当基准：
 * 建造型（投影、一键建造、成型判定）必须还原 NBT，预览必须显示转 180° 后的 NBT
 * （让主机正面朝向镜头）。楼梯背靠机壳、雕花地毯闭合成环这两条从 NBT 里逐格检查，
 * 避免 JSON 行列被镜像后“看起来还是成立的”。</p>
 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPVacuumCoolerGameTests {

    private static final ResourceLocation STRUCTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "vacuum_cooler_t2");
    private static final ResourceLocation SOURCE_NBT =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "gametest/vc_2.nbt");
    private static final ResourceLocation CARPET =
            ResourceLocation.fromNamespaceAndPath("ultramarine", "blue_carved_carpet");

    private static final int EXPECTED_STAIRS = 47;
    private static final int EXPECTED_CARPETS = 24;

    private GPVacuumCoolerGameTests() {
    }

    /** JSON 展开后的每一格必须与 NBT 完全一致；这是投影与一键建造的数据来源。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void structureMatchesSourceNbt(GameTestHelper helper) {
        GPStructurePattern layout = pattern();
        Source source = source(helper);
        helper.assertTrue(layout.width() == source.width()
                        && layout.height() == source.height()
                        && layout.depth() == source.depth(),
                "structure size " + layout.width() + "x" + layout.height() + "x" + layout.depth()
                        + " does not match source " + source.width() + "x" + source.height()
                        + "x" + source.depth());

        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        GPStructureMaster master = layout.master();
        BlockPos masterPos = controller(source.blocks());
        BlockPos anchor = GPStructureOrientation.frontTopLeft(masterPos, forwards, Direction.UP,
                false, master.column(), layout.height() - 1 - master.layer(),
                layout.depth() - 1 - master.row());

        Set<BlockPos> covered = new HashSet<>();
        for (int layer = 0; layer < layout.height(); layer++) {
            for (int row = 0; row < layout.depth(); row++) {
                for (int column = 0; column < layout.width(); column++) {
                    char symbol = layout.symbolAt(column, layer, row);
                    if (layout.isWildcard(symbol)) {
                        continue;
                    }
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, Direction.UP,
                            false, layout.height(), layout.depth(), column, layer, row);
                    BlockState expected = source.blocks().get(pos);
                    helper.assertTrue(expected != null,
                            "no source block at " + pos + " for symbol '" + symbol + "'");
                    BlockState built = GPStructureBuilder.stateFor(layout, symbol,
                            Direction.NORTH, false);
                    helper.assertTrue(built != null,
                            "cannot resolve symbol '" + symbol + "' at " + pos);
                    covered.add(pos);
                    if (built.getBlock() == GPBlocks.VACUUM_COOLER.get()) {
                        helper.assertTrue(expected.getBlock() == built.getBlock(),
                                "controller block mismatch at " + pos);
                    } else {
                        helper.assertTrue(built.equals(expected),
                                "state mismatch at " + pos + ": built " + built
                                        + " but source is " + expected);
                    }
                }
            }
        }
        helper.assertTrue(covered.equals(source.blocks().keySet()),
                "structure file and source NBT cover different cells");
        helper.succeed();
    }

    /**
     * 按一键建造的顺序逐格放置，最终状态必须仍然等于 NBT。
     *
     * <p>玻璃板会在邻居更新时重算连接位，所以“写进去的状态”和“放完后的状态”不一定相同；
     * 这里把整机真正放进世界，四个朝向下都验证玩家按一次建造后看到的结果。90° 朝向下
     * 连接位如果按逆旋转写，玻璃板就会连到空气上，这条测试会直接抓住。</p>
     */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void oneClickBuildMatchesSourceNbt(GameTestHelper helper) {
        GPStructurePattern layout = pattern();
        Source source = source(helper);
        GPStructureMaster master = layout.master();
        Direction[] facings = {
                Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
        };
        Rotation[] rotations = {
                Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180,
                Rotation.COUNTERCLOCKWISE_90
        };

        for (int index = 0; index < facings.length; index++) {
            Direction facing = facings[index];
            Rotation rotation = rotations[index];
            Direction forwards = GPStructureOrientation.patternForwards(facing);
            BlockPos origin = new BlockPos(0, index * 24 + 100, 0);
            BlockPos masterPos = origin.offset(12, 2, 12);
            BlockPos anchor = GPStructureOrientation.frontTopLeft(masterPos, forwards,
                    Direction.UP, false, master.column(), layout.height() - 1 - master.layer(),
                    layout.depth() - 1 - master.row());

            for (int x = -12; x <= 12; x++) {
                for (int y = -2; y <= 8; y++) {
                    for (int z = -12; z <= 12; z++) {
                        helper.getLevel().setBlock(masterPos.offset(x, y, z),
                                Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }

            for (int layer = 0; layer < layout.height(); layer++) {
                for (int row = 0; row < layout.depth(); row++) {
                    for (int column = 0; column < layout.width(); column++) {
                        char symbol = layout.symbolAt(column, layer, row);
                        if (layout.isWildcard(symbol)) {
                            continue;
                        }
                        BlockState state = GPStructureBuilder.stateFor(layout, symbol,
                                facing, false);
                        helper.assertTrue(state != null,
                                "cannot resolve symbol '" + symbol + "'");
                        if (state.getBlock() == GPBlocks.VACUUM_COOLER.get()) {
                            continue;
                        }
                        BlockPos pos = GPStructureOrientation.cell(anchor, forwards,
                                Direction.UP, false, layout.height(), layout.depth(),
                                column, layer, row);
                        helper.getLevel().setBlock(pos, state, Block.UPDATE_ALL);
                    }
                }
            }

            for (int layer = 0; layer < layout.height(); layer++) {
                for (int row = 0; row < layout.depth(); row++) {
                    for (int column = 0; column < layout.width(); column++) {
                        char symbol = layout.symbolAt(column, layer, row);
                        if (layout.isWildcard(symbol)) {
                            continue;
                        }
                        BlockPos pos = GPStructureOrientation.cell(anchor, forwards,
                                Direction.UP, false, layout.height(), layout.depth(),
                                column, layer, row);
                        BlockPos sourcePos = new BlockPos(source.width() - 1 - column,
                                layer, source.depth() - 1 - row);
                        BlockState expected = source.blocks().get(sourcePos);
                        helper.assertTrue(expected != null,
                                "missing source block at " + sourcePos
                                        + " for '" + symbol + "'");
                        if (expected.getBlock() == GPBlocks.VACUUM_COOLER.get()) {
                            continue;
                        }
                        BlockState actual = helper.getLevel().getBlockState(pos);
                        BlockState wanted = expected.rotate(rotation);
                        helper.assertTrue(actual.equals(wanted),
                                "one-click build mismatch facing " + facing + " at " + pos
                                        + " for '" + symbol + "': placed " + actual
                                        + " but expected " + wanted);
                    }
                }
            }
        }
        helper.succeed();
    }

    /** 预览必须等于“NBT 绕 Y 轴转 180°”，也就是主机面朝镜头、楼梯与地毯保持同一手性。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void previewMatchesRotatedSource(GameTestHelper helper) {
        GPStructureModel model = model();
        Source source = source(helper);
        helper.assertTrue(model.cells().size() == source.blocks().size(),
                "preview has " + model.cells().size() + " cells, source has "
                        + source.blocks().size());

        int controller = 0;
        for (GPStructureModel.Cell cell : model.cells()) {
            BlockPos pos = cell.pos();
            BlockPos sourcePos = new BlockPos(source.width() - 1 - pos.getX(), pos.getY(),
                    source.depth() - 1 - pos.getZ());
            BlockState expected = source.blocks().get(sourcePos);
            helper.assertTrue(expected != null,
                    "preview cell " + pos + " has no source block at " + sourcePos);
            if (cell.state().getBlock() == GPBlocks.VACUUM_COOLER.get()) {
                controller++;
                helper.assertTrue(expected.getBlock() == cell.state().getBlock(),
                        "controller block mismatch at " + pos);
                DirectionProperty facing = facing(cell.state());
                helper.assertTrue(facing != null, "controller has no facing property");
                helper.assertTrue(cell.state().getValue(facing) == Direction.SOUTH,
                        "preview controller should face the viewer (south), but faces "
                                + cell.state().getValue(facing));
                continue;
            }
            BlockState rotated = expected.rotate(Rotation.CLOCKWISE_180);
            helper.assertTrue(cell.state().equals(rotated),
                    "preview state mismatch at " + pos + " (source " + sourcePos + "): "
                            + cell.state() + " but expected " + rotated);
        }
        helper.assertTrue(controller == 1, "expected one controller in preview, found " + controller);
        helper.succeed();
    }

    /** 所有楼梯都是下半砖，且背面（facing 指向的高侧）朝向结构中心。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void stairsSitAgainstTheWall(GameTestHelper helper) {
        GPStructureModel model = model();
        int centerX = model.width() / 2;
        int centerZ = model.depth() / 2;
        Set<BlockPos> occupied = new HashSet<>();
        for (GPStructureModel.Cell cell : model.cells()) {
            occupied.add(cell.pos());
        }
        int stairs = 0;
        for (GPStructureModel.Cell cell : model.cells()) {
            BlockState state = cell.state();
            if (!state.hasProperty(BlockStateProperties.HALF)) {
                continue;
            }
            stairs++;
            helper.assertTrue(state.getValue(BlockStateProperties.HALF) == Half.BOTTOM,
                    "stair at " + cell.pos() + " is not a bottom stair");
            DirectionProperty facing = facing(state);
            helper.assertTrue(facing != null, "stair at " + cell.pos() + " has no facing");
            Direction direction = state.getValue(facing);
            helper.assertTrue(direction.getAxis().isHorizontal(),
                    "stair at " + cell.pos() + " faces " + direction);
            BlockPos pos = cell.pos();
            helper.assertTrue(occupied.contains(pos.relative(direction)),
                    "stair at " + pos + " has no wall behind its back (" + direction + ")");
            int before = Math.abs(pos.getX() - centerX) + Math.abs(pos.getZ() - centerZ);
            int after = Math.abs(pos.getX() + direction.getStepX() - centerX)
                    + Math.abs(pos.getZ() + direction.getStepZ() - centerZ);
            helper.assertTrue(after < before,
                    "stair at " + pos + " turns its back away from the wall (faces "
                            + direction + ")");
        }
        helper.assertTrue(stairs == EXPECTED_STAIRS,
                "expected " + EXPECTED_STAIRS + " stairs, found " + stairs);
        helper.succeed();
    }

    /** 雕花地毯必须是一圈闭合的环：每格恰好两个邻居、全部连通。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void carpetRingIsClosed(GameTestHelper helper) {
        GPStructureModel model = model();
        Block carpet = BuiltInRegistries.BLOCK.get(CARPET);
        helper.assertTrue(carpet != Blocks.AIR, "ultramarine blue_carved_carpet is not loaded");

        Set<BlockPos> tiles = new HashSet<>();
        for (GPStructureModel.Cell cell : model.cells()) {
            if (cell.state().getBlock() == carpet) {
                tiles.add(cell.pos());
            }
        }
        helper.assertTrue(tiles.size() == EXPECTED_CARPETS,
                "expected " + EXPECTED_CARPETS + " carpet tiles, found " + tiles.size());

        for (BlockPos pos : tiles) {
            int neighbours = 0;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (tiles.contains(pos.relative(direction))) {
                    neighbours++;
                }
            }
            helper.assertTrue(neighbours == 2,
                    "carpet at " + pos + " has " + neighbours + " carpet neighbours");
        }

        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        BlockPos start = tiles.iterator().next();
        open.push(start);
        visited.add(start);
        while (!open.isEmpty()) {
            BlockPos pos = open.pop();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (tiles.contains(next) && visited.add(next)) {
                    open.push(next);
                }
            }
        }
        helper.assertTrue(visited.size() == tiles.size(),
                "carpet ring is split into " + (tiles.size() - visited.size()) + " extra tiles");
        helper.succeed();
    }

    private static GPStructurePattern pattern() {
        GPStructurePattern layout = GPStructurePatterns.layout(STRUCTURE);
        if (layout == null) {
            throw new GameTestAssertException("structure " + STRUCTURE + " is not loaded");
        }
        return layout;
    }

    private static GPStructureModel model() {
        GPStructureModel model = GPStructureModel.of(STRUCTURE);
        if (model == null) {
            throw new GameTestAssertException("structure " + STRUCTURE + " could not be modelled");
        }
        return model;
    }

    private static BlockPos controller(Map<BlockPos, BlockState> blocks) {
        BlockPos found = null;
        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            if (entry.getValue().getBlock() != GPBlocks.VACUUM_COOLER.get()) {
                continue;
            }
            if (found != null) {
                throw new GameTestAssertException("source NBT has more than one controller");
            }
            found = entry.getKey();
        }
        if (found == null) {
            throw new GameTestAssertException("source NBT has no vacuum cooler controller");
        }
        return found;
    }

    private static DirectionProperty facing(BlockState state) {
        return state.getBlock().getStateDefinition().getProperty("facing")
                instanceof DirectionProperty direction ? direction : null;
    }

    private static Source source(GameTestHelper helper) {
        Resource resource = helper.getLevel().getServer().getResourceManager()
                .getResource(SOURCE_NBT)
                .orElseThrow(() -> new GameTestAssertException(
                        "missing resource " + SOURCE_NBT));
        CompoundTag root;
        try (InputStream stream = resource.open()) {
            root = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
        } catch (IOException error) {
            throw new GameTestAssertException("cannot read " + SOURCE_NBT + ": " + error);
        }

        ListTag size = root.getList("size", Tag.TAG_INT);
        HolderGetter<Block> registry = helper.getLevel().holderLookup(Registries.BLOCK);
        ListTag paletteTag = root.getList("palette", Tag.TAG_COMPOUND);
        List<BlockState> palette = new ArrayList<>(paletteTag.size());
        for (int index = 0; index < paletteTag.size(); index++) {
            palette.add(NbtUtils.readBlockState(registry, paletteTag.getCompound(index)));
        }

        Map<BlockPos, BlockState> blocks = new HashMap<>();
        ListTag blocksTag = root.getList("blocks", Tag.TAG_COMPOUND);
        for (int index = 0; index < blocksTag.size(); index++) {
            CompoundTag entry = blocksTag.getCompound(index);
            ListTag pos = entry.getList("pos", Tag.TAG_INT);
            blocks.put(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)),
                    palette.get(entry.getInt("state")));
        }
        return new Source(size.getInt(0), size.getInt(1), size.getInt(2), blocks);
    }

    private record Source(int width, int height, int depth, Map<BlockPos, BlockState> blocks) {
    }
}
