package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortField;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.gametest.GPStructureTestSupport.Source;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 仓室组装机的 NBT 结构回归与两条模式配方的运行期测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPPortAssemblyGameTests {

    private static final ResourceLocation STRUCTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "port_assembly");
    private static final ResourceLocation SOURCE_NBT =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "gametest/pa_1.nbt");
    private static final Map<String, String> LEGACY = Map.of(
            "minecraft:furnace", "goldenparadigm:port_assembly_controller");
    private static final BlockPos MASTER_RELATIVE = new BlockPos(1, 1, 0);

    private GPPortAssemblyGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void structureMatchesSourceNbt(GameTestHelper helper) {
        GPStructurePattern layout = GPStructureTestSupport.pattern(STRUCTURE);
        Source source = GPStructureTestSupport.source(helper, SOURCE_NBT, LEGACY);
        helper.assertTrue(layout.width() == source.width()
                        && layout.height() == source.height()
                        && layout.depth() == source.depth(),
                "structure size does not match source: " + layout.width() + "x"
                        + layout.height() + "x" + layout.depth() + " vs "
                        + source.width() + "x" + source.height() + "x" + source.depth());

        Direction authored = GPStructureTestSupport.authoredFacing(source);
        Direction forwards = GPStructureOrientation.patternForwards(authored);
        GPStructureMaster master = layout.master();
        BlockPos masterPos = GPStructureTestSupport.controller(source.blocks());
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
                            authored, false);
                    helper.assertTrue(built != null,
                            "cannot resolve symbol '" + symbol + "' at " + pos);
                    covered.add(pos);
                    if (built.getBlock() == GPBlocks.PORT_ASSEMBLY.get()) {
                        helper.assertTrue(expected.getBlock() == built.getBlock(),
                                "controller block mismatch at " + pos);
                    } else {
                        helper.assertTrue(built.equals(expected),
                                "state mismatch at " + pos + " for '" + symbol + "': built "
                                        + built + " but source is " + expected);
                    }
                }
            }
        }
        helper.assertTrue(covered.equals(source.blocks().keySet()),
                "structure file and source NBT cover different cells");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void previewMatchesSourceNbt(GameTestHelper helper) {
        GPStructureModel model = GPStructureTestSupport.model(STRUCTURE);
        Source source = GPStructureTestSupport.source(helper, SOURCE_NBT, LEGACY);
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
                "preview has " + model.cells().size() + " cells, source has "
                        + expected.size());

        int controllers = 0;
        for (GPStructureModel.Cell cell : model.cells()) {
            BlockState wanted = expected.get(cell.pos());
            helper.assertTrue(wanted != null,
                    "preview cell " + cell.pos() + " has no rotated source block");
            if (cell.state().getBlock() == GPBlocks.PORT_ASSEMBLY.get()) {
                controllers++;
                helper.assertTrue(wanted.getBlock() == cell.state().getBlock(),
                        "controller block mismatch at " + cell.pos());
                DirectionProperty facing = GPStructureTestSupport.facing(cell.state());
                helper.assertTrue(facing != null, "controller has no facing");
                helper.assertTrue(cell.state().getValue(facing) == Direction.SOUTH,
                        "preview controller should face south");
                continue;
            }
            helper.assertTrue(cell.state().equals(wanted),
                    "preview state mismatch at " + cell.pos() + ": " + cell.state()
                            + " but expected " + wanted);
        }
        helper.assertTrue(controllers == 1,
                "expected one controller in preview, found " + controllers);
        helper.succeed();
    }

    /** 仓室组装机各等级配方数值与材料符合规格。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void portAssemblyTierRecipesMatchSpecification(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<ResourceLocation, GPRecipe> byOutput = new HashMap<>();
        for (var holder : level.getRecipeManager()
                .getAllRecipesFor(GPRecipeTypes.PORT_ASSEMBLY.get())) {
            GPRecipe recipe = holder.value();
            if (!recipe.outputs().isEmpty()) {
                byOutput.put(recipe.outputs().getFirst().id(), recipe);
            }
        }
        record Expected(String output, String ingredient, int ticks, int energy) {
        }
        List<Expected> expected = List.of(
                new Expected("goldenparadigm:gt_port_energy_input_ulv",
                        "minecraft:redstone", 80, 32),
                new Expected("goldenparadigm:gt_port_energy_output_ulv",
                        "minecraft:redstone", 80, 32),
                new Expected("goldenparadigm:gt_port_general_input_ulv",
                        "avaritia_more_items:all_storage_cell_1k", 320, 128),
                new Expected("goldenparadigm:gt_port_general_output_ulv",
                        "avaritia_more_items:all_storage_cell_1k", 320, 128),
                new Expected("goldenparadigm:gt_port_item_input_lv",
                        "minecraft:chest", 64, 32),
                new Expected("goldenparadigm:gt_port_item_output_lv",
                        "minecraft:chest", 64, 32),
                new Expected("goldenparadigm:gt_port_fluid_input_lv",
                        "create:fluid_tank", 64, 32),
                new Expected("goldenparadigm:gt_port_fluid_output_lv",
                        "create:fluid_tank", 64, 32),
                new Expected("goldenparadigm:gt_port_essentia_input_lv",
                        "thaumcraft:jar_of_essentia", 64, 32),
                new Expected("goldenparadigm:gt_port_essentia_output_lv",
                        "thaumcraft:jar_of_essentia", 64, 32),
                new Expected("goldenparadigm:gt_port_chemical_input_lv",
                        "mekanism:basic_chemical_tank", 64, 32),
                new Expected("goldenparadigm:gt_port_chemical_output_lv",
                        "mekanism:basic_chemical_tank", 64, 32),
                new Expected("goldenparadigm:gt_port_energy_input_lv",
                        "minecraft:redstone_block", 160, 128),
                new Expected("goldenparadigm:gt_port_energy_output_lv",
                        "minecraft:redstone_block", 160, 128),
                new Expected("goldenparadigm:gt_port_general_input_lv",
                        "avaritia_more_items:all_storage_cell_4k", 640, 512),
                new Expected("goldenparadigm:gt_port_general_output_lv",
                        "avaritia_more_items:all_storage_cell_4k", 640, 512));
        for (Expected entry : expected) {
            ResourceLocation outputId = ResourceLocation.parse(entry.output());
            GPRecipe recipe = byOutput.get(outputId);
            helper.assertTrue(recipe != null,
                    "missing port assembly recipe for " + entry.output());
            helper.assertTrue(recipe.getProcessingTime() == entry.ticks()
                            && recipe.getEnergyPerTick() == entry.energy(),
                    entry.output() + " expected " + entry.ticks() + " ticks / "
                            + entry.energy() + " FE/t, got "
                            + recipe.getProcessingTime() + " ticks / "
                            + recipe.getEnergyPerTick() + " FE/t");
            helper.assertTrue(recipe.inputs().size() == 2
                            && recipe.inputs().stream().anyMatch(input ->
                            input.id().equals(ResourceLocation.parse(entry.ingredient())))
                            && recipe.inputs().stream().anyMatch(input ->
                            input.id().equals(ResourceLocation.parse(
                                    entry.output().contains("_lv")
                                            ? "goldenparadigm:shell_lv"
                                            : "goldenparadigm:shell_ulv"))),
                    "unexpected ingredients for " + entry.output() + ": "
                            + recipe.inputs());
        }
        helper.succeed();
    }

    /** 模式 1：1 铜质机壳 + 1 皮革 -> 1 ULV 输入总线。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void runsModeOneInputBus(GameTestHelper helper) {
        runRecipe(helper, 1, GPItems.PORT_ITEMS.get(GPPortKind.ITEM)
                .get(GPPortMode.INPUT).get(GPPortTier.ULV).get());
    }

    /** 模式 2：1 铜质机壳 + 1 皮革 -> 1 ULV 输出总线。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void runsModeTwoOutputBus(GameTestHelper helper) {
        runRecipe(helper, 2, GPItems.PORT_ITEMS.get(GPPortKind.ITEM)
                .get(GPPortMode.OUTPUT).get(GPPortTier.ULV).get());
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void craftingRecipeUsesListedTags(GameTestHelper helper) {
        ItemStack chest = new ItemStack(Items.CHEST);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        ItemStack shell = new ItemStack(GPBlocks.SHELL_LV.get());
        List<ItemStack> grid = List.of(
                chest, gold, chest,
                gold, shell, gold,
                bucket, gold, bucket);
        ServerLevel level = helper.getLevel();
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        ResourceLocation expectedId =
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID,
                        "port_assembly_controller");
        helper.assertTrue(found.isPresent() && found.get().id().equals(expectedId),
                "expected port_assembly_controller crafting recipe, got "
                        + found.map(h -> h.id().toString()).orElse("none"));

        List<ItemStack> wrongGrid = List.of(
                chest, gold, chest,
                gold, new ItemStack(GPBlocks.SHELL_ULV.get()), gold,
                bucket, gold, bucket);
        CraftingInput wrongInput = CraftingInput.of(3, 3, wrongGrid);
        boolean stillMatches = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, wrongInput, level)
                .map(holder -> holder.id().equals(expectedId))
                .orElse(false);
        helper.assertTrue(!stillMatches,
                "port assembly controller recipe must require iron casing shell_lv");
        helper.succeed();
    }

    private static void runRecipe(GameTestHelper helper, int mode, Item expected) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);

        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        GPStructureMaster masterCell = pattern.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());

        List<BlockPos> casingCells = new ArrayList<>();
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    } else if (symbol == 'x') {
                        casingCells.add(pos);
                    }
                }
            }
        }
        helper.assertTrue(casingCells.size() >= 3, "not enough casing cells for ports");

        BlockPos itemInPos = casingCells.get(0);
        BlockPos energyInPos = casingCells.get(1);
        BlockPos itemOutPos = casingCells.get(2);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, energyInPos, GPPortKind.ENERGY, GPPortMode.INPUT, GPPortTier.ULV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        continue;
                    }
                    if (pos.equals(itemInPos) || pos.equals(energyInPos) || pos.equals(itemOutPos)) {
                        continue;
                    }
                    level.setBlock(pos, GPStructureBuilder.stateFor(pattern, symbol,
                            Direction.NORTH, false), 3);
                }
            }
        }

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(level.getBlockEntity(master) instanceof AbstractGPHostBE,
                    "controller block entity must exist");
            AbstractGPHostBE machine = (AbstractGPHostBE) level.getBlockEntity(master);
            for (BlockPos pos : List.of(itemInPos, energyInPos, itemOutPos)) {
                if (level.getBlockEntity(pos) instanceof AbstractGPPortBE port) {
                    port.setText(GPPortField.MODE, String.valueOf(mode));
                }
            }
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemInPos);
            AbstractGPPortBE energy = (AbstractGPPortBE) level.getBlockEntity(energyInPos);
            input.itemHandler().insertItem(0,
                    new ItemStack(GPBlocks.CASINGS.get("shell_ulv").get(), 1), false);
            input.itemHandler().insertItem(1, new ItemStack(Items.LEATHER, 1), false);
            for (int i = 0; i < 200 && energy.energyStorage().receiveEnergy(100000, false) > 0; i++) {
                // 灌满能源仓。
            }
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(150, () -> {
            AbstractGPPortBE output = (AbstractGPPortBE) level.getBlockEntity(itemOutPos);
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemInPos);
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(expected),
                    "mode " + mode + " expected " + expected + ", got " + produced);
            helper.assertTrue(produced.getCount() == 1,
                    "mode " + mode + " expected exactly one item, got " + produced.getCount());
            helper.assertTrue(input.itemHandler().getStackInSlot(0).isEmpty()
                            && input.itemHandler().getStackInSlot(1).isEmpty(),
                    "mode " + mode + " expected both inputs to be consumed");
            helper.succeed();
        });
    }

    private static void placePort(ServerLevel level, BlockPos pos,
                                  GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        Block block = GPBlocks.PORT_BLOCKS.get(kind).get(mode).get(tier).get();
        level.setBlock(pos, block.defaultBlockState()
                .setValue(AbstractGPPortBlock.FACING, Direction.NORTH)
                .setValue(AbstractGPPortBlock.CASING, 0), 3);
    }
}
