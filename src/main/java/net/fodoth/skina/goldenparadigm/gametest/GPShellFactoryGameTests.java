package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureCandidates;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.gametest.GPStructureTestSupport.Source;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 机壳加工厂的 NBT 结构回归与运行期测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPShellFactoryGameTests {

    private static final ResourceLocation STRUCTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "shell_factory");
    private static final ResourceLocation SOURCE_NBT =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "gametest/shf_1.nbt");
    private static final Map<String, String> LEGACY = Map.of(
            "minecraft:furnace", "goldenparadigm:shell_factory_controller");
    private static final BlockPos MASTER_RELATIVE = new BlockPos(2, 1, 2);

    private static final String[] STAIR_VARIANTS = {
            "minecraft:cut_copper_stairs",
            "minecraft:exposed_cut_copper_stairs",
            "minecraft:weathered_cut_copper_stairs",
            "minecraft:oxidized_cut_copper_stairs",
            "minecraft:waxed_cut_copper_stairs",
            "minecraft:waxed_exposed_cut_copper_stairs",
            "minecraft:waxed_weathered_cut_copper_stairs",
            "minecraft:waxed_oxidized_cut_copper_stairs",
    };

    private static final String[] SLAB_VARIANTS = {
            "minecraft:cut_copper_slab",
            "minecraft:exposed_cut_copper_slab",
            "minecraft:weathered_cut_copper_slab",
            "minecraft:oxidized_cut_copper_slab",
            "minecraft:waxed_cut_copper_slab",
            "minecraft:waxed_exposed_cut_copper_slab",
            "minecraft:waxed_weathered_cut_copper_slab",
            "minecraft:waxed_oxidized_cut_copper_slab",
    };

    private GPShellFactoryGameTests() {
    }

    /** 铜楼梯与台阶的全部八种氧化／涂蜡变种都应被结构接受。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void acceptsAllCopperVariants(GameTestHelper helper) {
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        for (String id : STAIR_VARIANTS) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
            helper.assertTrue(block != Blocks.AIR, "missing stair variant " + id);
            BlockState state = block.defaultBlockState();
            helper.assertTrue(pattern.matches('b', state),
                    "stair variant not accepted for b: " + id);
            helper.assertTrue(pattern.matches('c', state),
                    "stair variant not accepted for c: " + id);
            helper.assertTrue(!pattern.matches('d', state),
                    "stair wrongly accepted as slab: " + id);
        }
        helper.assertTrue(GPStructureCandidates.forKey(pattern.keyAt('b')).size() == 8,
                "structure page should list all 8 stair variants");
        helper.assertTrue(GPStructureCandidates.forKey(pattern.keyAt('d')).size() == 8,
                "structure page should list all 8 slab variants");
        for (String id : SLAB_VARIANTS) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
            helper.assertTrue(block != Blocks.AIR, "missing slab variant " + id);
            BlockState state = block.defaultBlockState();
            helper.assertTrue(pattern.matches('d', state),
                    "slab variant not accepted for d: " + id);
            helper.assertTrue(!pattern.matches('b', state),
                    "slab wrongly accepted as stair: " + id);
        }

        Block altStairs = BuiltInRegistries.BLOCK.get(
                ResourceLocation.parse("minecraft:waxed_oxidized_cut_copper_stairs"));
        Block altSlab = BuiltInRegistries.BLOCK.get(
                ResourceLocation.parse("minecraft:exposed_cut_copper_slab"));
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        GPStructureMaster masterCell = pattern.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());

        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    BlockState state;
                    if (pattern.isWildcard(symbol)) {
                        state = Blocks.AIR.defaultBlockState();
                    } else if (symbol == 'b' || symbol == 'c') {
                        state = GPStructureBuilder.applyDeclaredState(
                                pattern.stateAt(symbol), altStairs);
                    } else if (symbol == 'd') {
                        state = GPStructureBuilder.applyDeclaredState(
                                pattern.stateAt(symbol), altSlab);
                    } else {
                        state = GPStructureBuilder.stateFor(pattern, symbol, Direction.NORTH, false);
                    }
                    level.setBlock(pos, state, 3);
                }
            }
        }

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(level.getBlockEntity(master) instanceof AbstractGPHostBE,
                    "controller block entity must exist");
            AbstractGPHostBE machine = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(machine.formStructure(null),
                    "structure with alternate copper variants must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            helper.succeed();
        });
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
                    if (built.getBlock() == GPBlocks.SHELL_FACTORY.get()) {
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
            if (cell.state().getBlock() == GPBlocks.SHELL_FACTORY.get()) {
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

    /** 按结构摆放主机与端口，投入 8 铁锭与能量，验证产出铁质机壳。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void formsAndRunsShellRecipe(GameTestHelper helper) {
        runShellRecipe(helper, Items.IRON_INGOT, "shell_lv", GPPortTier.ULV,
                0, 32, 16);
    }

    /** LV 能源仓加工铁质机壳：ULV 配方在 LV 机器上超频 1 次，128 FE/t、8 tick。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lvHatchOverclocksUlvRecipeOnce(GameTestHelper helper) {
        runShellRecipe(helper, Items.IRON_INGOT, "shell_lv", GPPortTier.LV,
                1, 128, 8);
    }

    /** 铜质机壳配方：8 铜锭、8 FE/t、16 tick，产出 1 铜质机壳；ULV 机器不能超频。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void runsCopperCasingRecipe(GameTestHelper helper) {
        var holders = helper.getLevel().getRecipeManager()
                .getAllRecipesFor(GPRecipeTypes.SHELL_FACTORY.get());
        var copperRecipe = holders.stream()
                .filter(holder -> holder.id().getPath().endsWith("copper_ingot_to_copper_casing"))
                .findFirst().orElse(null);
        helper.assertTrue(copperRecipe != null, "copper casing recipe should be loaded");
        helper.assertTrue(copperRecipe.value().getProcessingTime() == 16,
                "copper casing recipe should take 16 ticks");
        helper.assertTrue(copperRecipe.value().getEnergyPerTick() == 8,
                "copper casing recipe should cost 8 FE/t");
        helper.assertTrue(copperRecipe.value().inputs().size() == 1
                        && copperRecipe.value().inputs().getFirst().item() == Items.COPPER_INGOT
                        && copperRecipe.value().inputs().getFirst().amount() == 8L,
                "copper casing recipe should consume 8 copper ingots");
        var output = copperRecipe.value().outputs().getFirst();
        helper.assertTrue(output.toItemStack().is(GPBlocks.SHELL_ULV.get().asItem())
                        && output.amount() == 1L,
                "copper casing recipe should output one copper casing");
        runShellRecipe(helper, Items.COPPER_INGOT, "shell_ulv", GPPortTier.ULV,
                0, 8, 16);
    }

    private static void runShellRecipe(GameTestHelper helper, Item inputItem,
                                       String casingId, GPPortTier energyTier,
                                       int expectedOverclock, int expectedPower,
                                       int expectedLength) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);

        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        GPStructureMaster masterCell = pattern.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());

        BlockPos itemInPos = null;
        BlockPos energyInPos = null;
        BlockPos itemOutPos = null;
        int portIndex = 0;
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                        continue;
                    }
                    if (symbol == 'a') {
                        level.setBlock(pos, GPStructureBuilder.stateFor(pattern, symbol,
                                Direction.NORTH, false), 3);
                        continue;
                    }
                    if (layer == 1 && symbol == 'x' && portIndex < 3) {
                        GPPortKind kind = switch (portIndex) {
                            case 0 -> GPPortKind.ITEM;
                            case 1 -> GPPortKind.ENERGY;
                            default -> GPPortKind.ITEM;
                        };
                        GPPortMode mode = portIndex == 2 ? GPPortMode.OUTPUT : GPPortMode.INPUT;
                        Block port = GPBlocks.PORT_BLOCKS.get(kind).get(mode)
                                .get(portIndex == 1 ? energyTier : GPPortTier.ULV).get();
                        level.setBlock(pos, portState(port), 3);
                        if (portIndex == 0) {
                            itemInPos = pos;
                        } else if (portIndex == 1) {
                            energyInPos = pos;
                        } else {
                            itemOutPos = pos;
                        }
                        portIndex++;
                        continue;
                    }
                    level.setBlock(pos, GPStructureBuilder.stateFor(pattern, symbol,
                            Direction.NORTH, false), 3);
                }
            }
        }

        BlockPos itemIn = itemInPos;
        BlockPos energyIn = energyInPos;
        BlockPos itemOut = itemOutPos;
        helper.assertTrue(itemIn != null && energyIn != null && itemOut != null,
                "could not find enough casing cells for ports");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(level.getBlockEntity(master) instanceof AbstractGPHostBE,
                    "controller block entity must exist");
            AbstractGPHostBE machine = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            AbstractGPPortBE energy = (AbstractGPPortBE) level.getBlockEntity(energyIn);
            input.itemHandler().insertItem(0, new ItemStack(inputItem, 8), false);
            for (int i = 0; i < 200 && energy.energyStorage().receiveEnergy(100000, false) > 0; i++) {
                // 灌满能源仓。
            }
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(24, () -> {
            AbstractGPHostBE machine = (AbstractGPHostBE) level.getBlockEntity(master);
            helper.assertTrue(machine != null && machine.getRecipeLength() > 0,
                    "shell recipe should have started");
            helper.assertTrue(machine.effectiveOverclock() == expectedOverclock,
                    "expected " + expectedOverclock + " overclock steps, got "
                            + machine.effectiveOverclock());
            helper.assertTrue(machine.activePowerDraw().intValue() == expectedPower,
                    "expected " + expectedPower + " FE/t draw, got "
                            + machine.activePowerDraw());
            helper.assertTrue(machine.getRecipeLength() == expectedLength,
                    "expected " + expectedLength + " tick recipe length, got "
                            + machine.getRecipeLength());
        });

        helper.runAfterDelay(150, () -> {
            AbstractGPPortBE output = (AbstractGPPortBE) level.getBlockEntity(itemOut);
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            Block casing = GPBlocks.CASINGS.get(casingId).get();
            helper.assertTrue(produced.is(casing.asItem()),
                    "expected " + casingId + ", got " + produced);
            helper.assertTrue(produced.getCount() == 1,
                    "expected exactly one casing, got " + produced.getCount());
            helper.assertTrue(input.itemHandler().getStackInSlot(0).isEmpty(),
                    "expected all 8 input ingots to be consumed");
            helper.succeed();
        });
    }

    private static BlockState portState(Block block) {
        return block.defaultBlockState()
                .setValue(AbstractGPPortBlock.FACING, Direction.NORTH)
                .setValue(AbstractGPPortBlock.CASING, 0);
    }
}
