package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.Set;

/** 投影仪拷贝结构与替换方块建造的回归测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPProjectorGameTests {

    private static final BlockPos MASTER_RELATIVE = new BlockPos(1, 1, 1);

    private GPProjectorGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void copiedStructureRoundTrips(GameTestHelper helper) {
        Block port = GPBlocks.PORT_BLOCKS.get(GPPortKind.ITEM).get(GPPortMode.INPUT)
                .get(GPPortTier.ULV).get();
        ResourceLocation structure = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "vacuum_cooler");
        GPProjectorItem.CopiedStructure copied = new GPProjectorItem.CopiedStructure(
                structure, 2, "gui.goldenparadigm.structure.vacuum_cooler",
                Map.of(new BlockPos(1, 2, 3), port));
        ItemStack projector = new ItemStack(GPItems.PROJECTOR.get());
        GPProjectorItem.setCopiedStructure(projector, copied);
        GPProjectorItem.CopiedStructure read = GPProjectorItem.copiedStructure(projector);
        helper.assertTrue(copied.equals(read),
                "copied structure did not round-trip: " + read);
        helper.assertTrue(Boolean.TRUE.equals(
                        projector.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)),
                "copied projector should have glint");
        GPProjectorItem.clearCopiedStructure(projector);
        helper.assertTrue(GPProjectorItem.copiedStructure(projector) == null,
                "cleared projector should have no copied structure");
        helper.assertTrue(projector.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) == null,
                "cleared projector should lose glint");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void buildAppliesCopiedEdits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern layout = GPStructurePatterns.layout(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "vacuum_cooler"));
        helper.assertTrue(layout != null, "vacuum_cooler structure must be loaded");

        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        GPStructureMaster masterCell = layout.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), layout.height() - 1 - masterCell.layer(),
                layout.depth() - 1 - masterCell.row());

        Block port = GPBlocks.PORT_BLOCKS.get(GPPortKind.ITEM).get(GPPortMode.INPUT)
                .get(GPPortTier.ULV).get();
        BlockPos editedModelPos = new BlockPos(0, 0, 0);
        Map<BlockPos, Block> edits = Map.of(editedModelPos, port);

        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild = true;
        player.onUpdateAbilities();
        GPStructureBuilder.build(level, master, layout, forwards, up, false,
                player, Set.of(), edits);

        BlockPos editedPos = GPStructureOrientation.cell(anchor, forwards, up, false,
                layout.height(), layout.depth(), 0, 0, 0);
        helper.assertTrue(level.getBlockState(editedPos).getBlock() == port,
                "edited cell should be the copied port, got " + level.getBlockState(editedPos));

        BlockPos casingPos = GPStructureOrientation.cell(anchor, forwards, up, false,
                layout.height(), layout.depth(), 2, 0, 0);
        Block casing = GPBlocks.CASINGS.get("shell_aluminum").get();
        helper.assertTrue(level.getBlockState(casingPos).getBlock() == casing,
                "non-edited cell should keep the default casing, got "
                        + level.getBlockState(casingPos));
        helper.succeed();
    }
}
