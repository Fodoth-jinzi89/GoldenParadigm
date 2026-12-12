package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.gametest.GPStructureTestSupport.Source;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基础反应釜与进阶反应釜的 NBT 直出回归测试。
 *
 * <p>NBT 主机朝向分别是西（基础釜）和北（进阶釜）。这里按各自朝向逐格比对建造型，
 * 并把预览与四个朝向的一键建造一起覆盖，重点验证上半楼梯、栏杆/墙的四面连接和灯笼。</p>
 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPReactorStructureGameTests {

    private static final Map<String, String> BASIC_LEGACY = Map.of(
            "goldentweaks:shell_pe", "goldenparadigm:shell_pe",
            "goldentweaks:coil_copper", "goldenparadigm:coil_copper",
            "goldentweaks:chemical_plant_controller",
            "goldenparadigm:chemical_plant_controller");

    private record Case(ResourceLocation structure, ResourceLocation nbt,
                        Map<String, String> legacy) {
    }

    private static final Case BASIC_CASE =
            new Case(id("chemical_reactor"), nbt("bcp_1.nbt"), BASIC_LEGACY);
    private static final Case BASIC_T2 =
            new Case(id("chemical_reactor_t2"), nbt("bcp_2.nbt"), BASIC_LEGACY);
    private static final Case ADVANCED =
            new Case(id("advanced_chemical_reactor"), nbt("acp_1.nbt"), Map.of());
    private static final Case ADVANCED_T2 =
            new Case(id("advanced_chemical_reactor_t2"), nbt("acp_2.nbt"), Map.of());
    private static final List<Case> ALL =
            List.of(BASIC_CASE, BASIC_T2, ADVANCED, ADVANCED_T2);

    private GPReactorStructureGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void buildsMatchSourceNbt(GameTestHelper helper) {
        for (Case current : ALL) {
            GPStructurePattern layout = GPStructureTestSupport.pattern(current.structure());
            Source source = GPStructureTestSupport.source(helper, current.nbt(), current.legacy());
            Direction authored = GPStructureTestSupport.authoredFacing(source);
            Direction forwards = GPStructureOrientation.patternForwards(authored);
            GPStructureMaster master = layout.master();
            BlockPos masterPos = GPStructureTestSupport.controller(source.blocks());
            BlockPos anchor = GPStructureOrientation.frontTopLeft(masterPos, forwards,
                    Direction.UP, false, master.column(), layout.height() - 1 - master.layer(),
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
                                current.structure() + ": no source block at " + pos
                                        + " for '" + symbol + "'");
                        BlockState built = GPStructureBuilder.stateFor(layout, symbol, authored, false);
                        helper.assertTrue(built != null,
                                current.structure() + ": cannot resolve '" + symbol + "'");
                        covered.add(pos);
                        if (isController(built)) {
                            helper.assertTrue(expected.getBlock() == built.getBlock(),
                                    current.structure() + ": controller mismatch at " + pos);
                        } else {
                            helper.assertTrue(built.equals(expected),
                                    current.structure() + ": state mismatch at " + pos
                                            + " for '" + symbol + "': built " + built
                                            + " but source is " + expected);
                        }
                    }
                }
            }
            helper.assertTrue(covered.equals(source.blocks().keySet()),
                    current.structure() + ": structure file and source cover different cells");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void previewMatchesSourceNbt(GameTestHelper helper) {
        for (Case current : ALL) {
            GPStructureModel model = GPStructureTestSupport.model(current.structure());
            Source source = GPStructureTestSupport.source(helper, current.nbt(), current.legacy());
            Direction authored = GPStructureTestSupport.authoredFacing(source);
            int previewSteps = GPStructureTestSupport.steps(authored, Direction.SOUTH);
            Rotation rotation = GPStructureTestSupport.rotationFor(previewSteps);
            int centerX = (source.width() - 1) / 2;
            int centerZ = (source.depth() - 1) / 2;

            Map<BlockPos, BlockState> expected = new HashMap<>();
            for (Map.Entry<BlockPos, BlockState> entry : source.blocks().entrySet()) {
                BlockPos pos = GPStructureTestSupport.rotateHorizontal(entry.getKey(),
                        previewSteps, centerX, centerZ);
                expected.put(pos, entry.getValue().rotate(rotation));
            }
            helper.assertTrue(model.cells().size() == expected.size(),
                    current.structure() + ": preview has " + model.cells().size()
                            + " cells, source has " + expected.size());

            int controllers = 0;
            for (GPStructureModel.Cell cell : model.cells()) {
                BlockState wanted = expected.get(cell.pos());
                helper.assertTrue(wanted != null,
                        current.structure() + ": preview cell " + cell.pos()
                                + " has no source block");
                if (isController(cell.state())) {
                    controllers++;
                    helper.assertTrue(wanted.getBlock() == cell.state().getBlock(),
                            current.structure() + ": controller block mismatch");
                    DirectionProperty facing = GPStructureTestSupport.facing(cell.state());
                    helper.assertTrue(facing != null,
                            current.structure() + ": controller has no facing");
                    helper.assertTrue(cell.state().getValue(facing) == Direction.SOUTH,
                            current.structure() + ": controller should face south");
                    continue;
                }
                helper.assertTrue(cell.state().equals(wanted),
                        current.structure() + ": preview mismatch at " + cell.pos()
                                + ": " + cell.state() + " but expected " + wanted);
            }
            helper.assertTrue(controllers == 1,
                    current.structure() + ": expected one controller, found " + controllers);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void oneClickMatchesSourceNbt(GameTestHelper helper) {
        oneClick(helper, BASIC_T2, 0);
        oneClick(helper, ADVANCED_T2, 200);
        helper.succeed();
    }

    private static void oneClick(GameTestHelper helper, Case current, int baseY) {
        GPStructurePattern layout = GPStructureTestSupport.pattern(current.structure());
        Source source = GPStructureTestSupport.source(helper, current.nbt(), current.legacy());
        Direction authored = GPStructureTestSupport.authoredFacing(source);
        GPStructureMaster master = layout.master();
        Direction[] facings = {
                Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
        };

        for (int index = 0; index < facings.length; index++) {
            Direction facing = facings[index];
            Rotation rotation = GPStructureTestSupport.rotationFor(
                    GPStructureTestSupport.steps(authored, facing));
            Direction forwards = GPStructureOrientation.patternForwards(facing);
            BlockPos masterPos = new BlockPos(index * 40 + 20, baseY + 80, 20);
            BlockPos anchor = GPStructureOrientation.frontTopLeft(masterPos, forwards,
                    Direction.UP, false, master.column(), layout.height() - 1 - master.layer(),
                    layout.depth() - 1 - master.row());

            for (int layer = 0; layer < layout.height(); layer++) {
                for (int row = 0; row < layout.depth(); row++) {
                    for (int column = 0; column < layout.width(); column++) {
                        char symbol = layout.symbolAt(column, layer, row);
                        if (layout.isWildcard(symbol)) {
                            continue;
                        }
                        BlockState state = GPStructureBuilder.stateFor(layout, symbol, facing, false);
                        helper.assertTrue(state != null,
                                current.structure() + ": cannot resolve '" + symbol + "'");
                        if (isController(state)) {
                            continue;
                        }
                        BlockPos pos = GPStructureOrientation.cell(anchor, forwards, Direction.UP,
                                false, layout.height(), layout.depth(), column, layer, row);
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
                        BlockPos pos = GPStructureOrientation.cell(anchor, forwards, Direction.UP,
                                false, layout.height(), layout.depth(), column, layer, row);
                        BlockPos sourcePos = GPStructureTestSupport.sourcePosition(source,
                                authored, column, layer, row);
                        BlockState expected = source.blocks().get(sourcePos);
                        helper.assertTrue(expected != null,
                                current.structure() + ": missing source block at " + sourcePos);
                        if (isController(expected)) {
                            continue;
                        }
                        BlockState actual = helper.getLevel().getBlockState(pos);
                        BlockState wanted = expected.rotate(rotation);
                        helper.assertTrue(actual.equals(wanted),
                                current.structure() + " facing " + facing + " at " + pos
                                        + " for '" + symbol + "': placed " + actual
                                        + " but expected " + wanted);
                    }
                }
            }
        }
    }

    private static boolean isController(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("controller");
    }

    private static ResourceLocation id(String structure) {
        return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, structure);
    }

    private static ResourceLocation nbt(String file) {
        return ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "gametest/" + file);
    }
}
