package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.fodoth.skina.goldenparadigm.compat.mioicif.GPMioIcifBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Singularity Iteration 结构页与投影/放置兼容。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPMioIcifGameTests {

    private GPMioIcifGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void pageSourcesProvideModels(GameTestHelper helper) {
        List<GPStructurePageSource> sources = GPMioIcifBridge.pageSources();
        helper.assertTrue(!sources.isEmpty(), "no mio_icif structure pages");
        helper.assertTrue(sources.stream().noneMatch(source ->
                        source.id().getPath().contains("blast_furnace")),
                "blast furnace must stay unsupported");
        helper.assertTrue(sources.stream().noneMatch(source ->
                        source.id().getPath().contains("fermenter")),
                "fermenter must stay unsupported");
        helper.assertTrue(sources.stream().noneMatch(source ->
                        source.id().getPath().contains("fluid_reactor")),
                "fluid reactor should be merged into the nuclear reactor page");

        boolean nuclear = false;
        boolean fusion = false;
        boolean steamTunnel = false;
        boolean gesu = false;
        for (GPStructurePageSource source : sources) {
            helper.assertTrue(!source.catalysts().isEmpty(), source.id() + " has no catalysts");
            helper.assertTrue(source.flatCandidates(),
                    source.id() + " should list every candidate");
            GPStructureModel model = source.model(1);
            helper.assertTrue(model != null && !model.cells().isEmpty(),
                    source.id() + " has no model");
            helper.assertTrue(model.cells().stream()
                            .anyMatch(cell -> cell.pos().equals(model.controller())),
                    source.id() + " has no controller cell");

            if (source.id().getPath().contains("nuclear_reactor")) {
                nuclear = true;
                helper.assertTrue(source.tierCount() == 2,
                        "nuclear reactor should have 2 tiers");
                helper.assertTrue(source.model(2) != null,
                        "nuclear reactor tier 2 is missing");
            }
            if (source.id().getPath().contains("fusion_reactor")) {
                fusion = true;
                List<GPStructureModel.Cell> ports = model.cells().stream()
                        .filter(cell -> cell.candidates().size() > 1)
                        .toList();
                helper.assertTrue(ports.size() == 9,
                        "fusion should have 9 selectable ports, got " + ports.size());
                helper.assertTrue(ports.stream().map(cell -> cell.state().getBlock())
                                .distinct().count() == 8,
                        "fusion default ports should use all 8 candidates once");
                Block vacuum = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(
                        "mio_icif", "fusion/block_fusion_vacuum_vessel"));
                helper.assertTrue(ports.stream()
                                .filter(cell -> cell.state().getBlock() == vacuum).count() == 2,
                        "extra fusion port should default to the vacuum vessel");
            }
            if (source.id().getPath().contains("steam_tunnel")) {
                steamTunnel = true;
                BlockState controller = model.cells().stream()
                        .filter(cell -> cell.pos().equals(model.controller()))
                        .findFirst().orElseThrow().state();
                helper.assertTrue(facing(controller) == Direction.SOUTH,
                        "steam tunnel controller should face south in preview");
            }
            if (source.id().getPath().contains("gesu")) {
                gesu = true;
                BlockState controller = model.cells().stream()
                        .filter(cell -> cell.pos().equals(model.controller()))
                        .findFirst().orElseThrow().state();
                helper.assertTrue(facing(controller) == Direction.SOUTH,
                        "gesu controller should face south in preview");
            }
        }
        helper.assertTrue(nuclear, "missing nuclear reactor page");
        helper.assertTrue(fusion, "missing fusion reactor page");
        helper.assertTrue(steamTunnel, "missing steam tunnel page");
        helper.assertTrue(gesu, "missing gesu page");
        helper.succeed();
    }

    private static Direction facing(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty direction
                    && property.getName().equals("facing")) {
                return state.getValue(direction);
            }
        }
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void placesControllerStructure(GameTestHelper helper) {
        Block controller = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("mio_icif", "wiring/block_gesu_core"));
        helper.assertTrue(!controller.defaultBlockState().isAir(), "gesu controller is missing");

        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild = true;
        player.onUpdateAbilities();

        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.getLevel().setBlock(pos, controller.defaultBlockState(), Block.UPDATE_ALL);
        helper.assertTrue(GPMioIcifBridge.isController(helper.getLevel(), pos),
                "gesu controller not recognized");

        List<GPMioIcifBridge.GPGhostCell> before =
                GPMioIcifBridge.ghostCells(helper.getLevel(), pos);
        helper.assertTrue(!before.isEmpty(), "no ghosts for gesu structure");
        helper.assertTrue(GPMioIcifBridge.build(helper.getLevel(), player, pos),
                "build placed nothing for gesu structure");
        List<GPMioIcifBridge.GPGhostCell> after =
                GPMioIcifBridge.ghostCells(helper.getLevel(), pos);
        helper.assertTrue(after.size() < before.size(),
                "build did not reduce ghosts: " + before.size() + " -> " + after.size());
        helper.succeed();
    }
}
