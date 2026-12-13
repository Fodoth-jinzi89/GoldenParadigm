package net.fodoth.skina.goldenparadigm.gametest;

import com.valoryk.envirotech.m_voidminer.MVoidMiner;
import com.valoryk.vlib.core.obj.block.withtile.VLDirectionalTileBlock;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.valkyrie.GPValkyrieBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** ValkyrieLib 外部多方块的结构页与投影/放置兼容。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPExternalStructureGameTests {

    private GPExternalStructureGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void pageSourcesProvideModels(GameTestHelper helper) {
        List<GPStructurePageSource> sources = GPValkyrieBridge.pageSources();
        helper.assertTrue(sources.size() == 14,
                "expected 8 void miner + 6 lunar pages, got " + sources.size());
        int voidPages = 0;
        int lunarPages = 0;
        for (GPStructurePageSource source : sources) {
            helper.assertTrue(source.tierCount() == 1,
                    source.id() + " should be a single-tier page");
            helper.assertTrue(!source.catalysts().isEmpty(), source.id() + " has no catalysts");
            helper.assertTrue(source.flatCandidates(), source.id() + " should flatten candidates");
            helper.assertTrue(source.titleKey().startsWith("gui.goldenparadigm.structure."),
                    source.id() + " title is not using the localised key: " + source.titleKey());
            GPStructureModel model = source.model(1);
            helper.assertTrue(model != null && !model.cells().isEmpty(),
                    source.id() + " has no model");
            helper.assertTrue(model.cells().stream()
                            .anyMatch(cell -> cell.pos().equals(model.controller())),
                    source.id() + " has no controller cell");
            helper.assertTrue(model.cells().stream()
                            .anyMatch(cell -> cell.candidates().size() > 1),
                    source.id() + " lists only one candidate per position");
            helper.assertTrue(model.cells().stream()
                            .flatMap(cell -> cell.candidates().stream())
                            .allMatch(stack -> stack.getItem() instanceof BlockItem),
                    source.id() + " has non-block candidates");
            String path = source.id().getPath();
            if (path.contains("void_miner")) {
                voidPages++;
                if (path.equals("structure/void_miner_1")) {
                    helper.assertTrue(model.cells().size() == 48,
                            "void miner tier 1 cells " + model.cells().size());
                    helper.assertTrue(model.controller().getY() == model.height() - 1,
                            "void miner floor should be down: controller=" + model.controller()
                                    + " height=" + model.height());
                    BlockState controller = model.cells().stream()
                            .filter(cell -> cell.pos().equals(model.controller()))
                            .findFirst().orElseThrow().state();
                    helper.assertTrue(controller.getValue(VLDirectionalTileBlock.FACING)
                                    == Direction.DOWN,
                            "void miner host should face down");
                }
            } else if (path.contains("lunar")) {
                lunarPages++;
                if (path.equals("structure/lunar_array_1")) {
                    helper.assertTrue(model.cells().size() == 30,
                            "lunar tier 1 cells " + model.cells().size());
                    helper.assertTrue(model.controller().getY() == 0,
                            "lunar floor should be down: controller=" + model.controller());
                }
            }
        }
        helper.assertTrue(voidPages == 8, "expected 8 void miner pages, got " + voidPages);
        helper.assertTrue(lunarPages == 6, "expected 6 lunar pages, got " + lunarPages);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void placesExternalControllers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild = true;
        player.onUpdateAbilities();
        placeAndBuild(helper, player, helper.absolutePos(new BlockPos(2, 2, 2)),
                MVoidMiner.LITHERITE_VOID_MINER_CCU);
        Block lunar = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(
                "etlunar", "lunar_cont_1"));
        helper.assertTrue(!lunar.defaultBlockState().isAir(), "lunar controller is missing");
        placeAndBuild(helper, player, helper.absolutePos(new BlockPos(30, 2, 2)), lunar);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void rotatesWithControllerFacing(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockState down = MVoidMiner.LITHERITE_VOID_MINER_CCU.defaultBlockState();
        helper.getLevel().setBlock(pos, down, Block.UPDATE_ALL);
        Set<BlockPos> downGhosts = ghosts(GPValkyrieBridge.ghostCells(helper.getLevel(), pos));
        helper.assertTrue(!downGhosts.isEmpty(), "no ghosts facing down");

        helper.getLevel().setBlock(pos, down.setValue(VLDirectionalTileBlock.FACING, Direction.UP),
                Block.UPDATE_ALL);
        Set<BlockPos> upGhosts = ghosts(GPValkyrieBridge.ghostCells(helper.getLevel(), pos));
        helper.assertTrue(!upGhosts.isEmpty(), "no ghosts facing up");
        helper.assertFalse(downGhosts.equals(upGhosts), "projector did not follow controller rotation");
        helper.succeed();
    }

    private static Set<BlockPos> ghosts(List<GPValkyrieBridge.GPGhostCell> cells) {
        return cells.stream().map(GPValkyrieBridge.GPGhostCell::pos).collect(Collectors.toSet());
    }

    private static void placeAndBuild(GameTestHelper helper, Player player, BlockPos pos, Block block) {
        helper.getLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        helper.assertTrue(GPValkyrieBridge.isController(helper.getLevel(), pos),
                "controller block entity not recognized at " + pos);
        List<GPValkyrieBridge.GPGhostCell> before =
                GPValkyrieBridge.ghostCells(helper.getLevel(), pos);
        helper.assertTrue(!before.isEmpty(), "no ghosts for " + pos);
        helper.assertTrue(GPValkyrieBridge.build(helper.getLevel(), player, pos),
                "build placed nothing for " + pos);
        List<GPValkyrieBridge.GPGhostCell> after =
                GPValkyrieBridge.ghostCells(helper.getLevel(), pos);
        helper.assertTrue(after.size() < before.size(),
                "build did not reduce ghosts at " + pos + ": " + before.size() + " -> " + after.size());
    }
}
