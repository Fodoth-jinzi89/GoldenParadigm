package net.fodoth.skina.goldenparadigm.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStatus;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStructureProblem;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortField;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPCoalGeneratorRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipe;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureBuilder;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureMaster;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructureOrientation;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.fodoth.skina.goldenparadigm.impl.common.recipe.GPCoalGeneratorFuel;
import net.fodoth.skina.goldenparadigm.gametest.GPStructureTestSupport.Source;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeSerializers;
import net.fodoth.skina.goldenparadigm.registry.GPRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 燃煤发电机的 NBT 结构回归与产能运行期测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPCoalGeneratorGameTests {

    private static final ResourceLocation STRUCTURE =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "coal_generator");
    private static final ResourceLocation SOURCE_NBT =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "gametest/cg_1.nbt");
    private static final Map<String, String> LEGACY = Map.of(
            "minecraft:furnace", "goldenparadigm:coal_generator_controller");
    private static final BlockPos MASTER_RELATIVE = new BlockPos(3, 1, 0);
    private static final long COAL_FUEL_VALUE = 20480L;

    private GPCoalGeneratorGameTests() {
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
                    if (built.getBlock() == GPBlocks.COAL_GENERATOR.get()) {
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
            if (cell.state().getBlock() == GPBlocks.COAL_GENERATOR.get()) {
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

    /** 结构页候选栏不列出能量输入仓，但仍保留动力仓与其他端口。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void previewCandidatesHideEnergyInputHatch(GameTestHelper helper) {
        GPStructureModel model = GPStructureTestSupport.model(STRUCTURE);
        int energyInputs = 0;
        int energyOutputs = 0;
        for (GPStructureModel.Cell cell : model.allCells()) {
            for (ItemStack stack : cell.candidates()) {
                if (!(stack.getItem() instanceof BlockItem item)
                        || !(item.getBlock() instanceof AbstractGPPortBlock port)
                        || port.kind() != GPPortKind.ENERGY) {
                    continue;
                }
                if (port.mode() == GPPortMode.INPUT) {
                    energyInputs++;
                } else {
                    energyOutputs++;
                }
            }
        }
        helper.assertTrue(energyInputs == 0,
                "energy input hatches must not be listed as replaceable blocks, found "
                        + energyInputs);
        helper.assertTrue(energyOutputs > 0,
                "dynamo hatches should remain available in the candidate list");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void requiresExactlyOneDynamoAndRejectsEnergyInput(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(!machine.formStructure(null),
                    "structure with no dynamo must not form");

            BlockPos dynamoPos = xCells.get(0);
            BlockPos energyInPos = xCells.get(3);
            level.setBlock(dynamoPos,
                    portState(GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.ULV), 3);
            level.setBlock(energyInPos,
                    portState(GPPortKind.ENERGY, GPPortMode.INPUT, GPPortTier.ULV), 3);
            helper.assertTrue(!machine.formStructure(null),
                    "structure with an energy input hatch must not form");

            level.setBlock(energyInPos,
                    GPStructureBuilder.stateFor(pattern, 'x', Direction.NORTH, false), 3);
            level.setBlock(xCells.get(4),
                    portState(GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.ULV), 3);
            helper.assertTrue(!machine.formStructure(null),
                    "structure with two dynamo hatches must not form");

            level.setBlock(xCells.get(4),
                    GPStructureBuilder.stateFor(pattern, 'x', Direction.NORTH, false), 3);
            helper.assertTrue(machine.formStructure(null),
                    "structure with exactly one dynamo must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");

            // 参与频道能源的输出总成也可以作为唯一的能量出口。
            machine.invalidateStructure();
            level.setBlock(xCells.get(0),
                    portState(GPPortKind.GENERAL, GPPortMode.OUTPUT, GPPortTier.ULV), 3);
            helper.assertTrue(machine.formStructure(null),
                    "structure with one energy-joined output assembly must form");

            // 参与频道能源的输出总成与动力仓同时存在时有两个能量出口，不成型。
            machine.invalidateStructure();
            level.setBlock(xCells.get(4),
                    portState(GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.ULV), 3);
            helper.assertTrue(!machine.formStructure(null),
                    "energy-joined output assembly plus a dynamo must not form");

            // 关闭输出总成的频道能源参与后，它不再计入能量出口。
            AbstractGPPortBE assembly = port(level, xCells.get(0));
            assembly.toggleJoinsEnergyChannel();
            level.setBlock(xCells.get(4),
                    GPStructureBuilder.stateFor(pattern, 'x', Direction.NORTH, false), 3);
            helper.assertTrue(!machine.formStructure(null),
                    "output assembly outside the energy channel alone must not form");

            level.setBlock(xCells.get(4),
                    portState(GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.ULV), 3);
            helper.assertTrue(machine.formStructure(null),
                    "output assembly outside the energy channel plus a dynamo must form");
            helper.succeed();
        });
    }

    /** 结构失败诊断：缺少方块给出首个预期方块与绝对坐标；数量不足给出计数。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void structureProblemDiagnostics(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);
        helper.assertTrue(!xCells.isEmpty(), "coal generator must contain casing cells");

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(!machine.formStructure(null),
                    "structure without an energy outlet must not form");
            GPHostStructureProblem problem = machine.structureProblem();
            helper.assertTrue(problem.kind() == GPHostStructureProblem.Kind.DYNAMO_COUNT,
                    "expected dynamo count diagnostic, got " + problem);
            helper.assertTrue(problem.count() == 0 && problem.required() == 1,
                    "expected 0 / 1 dynamo count, got " + problem);

            BlockPos missing = xCells.get(0);
            level.setBlock(missing, Blocks.AIR.defaultBlockState(), 3);
            helper.assertTrue(!machine.formStructure(null),
                    "structure with a missing casing must not form");
            problem = machine.structureProblem();
            helper.assertTrue(problem.kind() == GPHostStructureProblem.Kind.EXPECTED_BLOCK,
                    "expected block diagnostic, got " + problem);
            helper.assertTrue(missing.equals(problem.pos()),
                    "diagnostic should point at missing casing " + missing
                            + ", got " + problem.pos());
            helper.assertTrue(problem.block() == GPBlocks.SHELL_ULV.get(),
                    "diagnostic should name copper casing, got " + problem.block());

            // 用端口占满机壳格：图案仍匹配，但机壳数量不足。
            for (BlockPos pos : xCells) {
                level.setBlock(pos,
                        portState(GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.ULV), 3);
            }
            helper.assertTrue(!machine.formStructure(null),
                    "structure with too few casings must not form");
            problem = machine.structureProblem();
            helper.assertTrue(problem.kind() == GPHostStructureProblem.Kind.CASING_COUNT,
                    "expected casing count diagnostic, got " + problem);
            helper.assertTrue(problem.count() == 0 && problem.required() == 8,
                    "expected 0 / 8 casings, got " + problem);
            helper.assertTrue(problem.block() == GPBlocks.SHELL_ULV.get(),
                    "diagnostic should name copper casing, got " + problem.block());
            helper.succeed();
        });
    }

    /** 开启频道能源的输出总成同时承接物品产物与电量输出。 */
    @GameTest(template = "empty", timeoutTicks = 320)
    public static void outputAssemblyCarriesItemsAndEnergy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos generalOutPos = xCells.get(0);
        placePort(level, generalOutPos, GPPortKind.GENERAL, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemIn = placePort(level, itemInPos,
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null),
                    "structure with an energy-joined output assembly must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemIn).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(45, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.activePowerDraw().intValue() == 128,
                    "HV output assembly should output 128 FE/t, got " + machine.activePowerDraw());
        });

        helper.runAfterDelay(280, () -> {
            AbstractGPPortBE output = port(level, generalOutPos);
            boolean hasDye = false;
            for (int slot = 0; slot < output.itemHandler().getSlots(); slot++) {
                if (output.itemHandler().getStackInSlot(slot).is(Items.LIGHT_GRAY_DYE)) {
                    hasDye = true;
                    break;
                }
            }
            helper.assertTrue(hasDye,
                    "output assembly should receive the dye item product");
            helper.assertTrue(output.energyStorage().getEnergyStored() == COAL_FUEL_VALUE,
                    "output assembly should hold the whole fuel value, got "
                            + output.energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** HV 动力仓按 128 FE/t 烧完一份煤，产出淡灰色染料并确实把能量写入动力仓。 */
    @GameTest(template = "empty", timeoutTicks = 320)
    public static void burnsFuelAndOutputsDye(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        BlockPos dynamo = placePort(level, dynamoPos,
                GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemIn = placePort(level, itemInPos,
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        BlockPos itemOut = placePort(level, itemOutPos,
                GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            input.itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(40, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.activePowerDraw().intValue() == 128,
                    "HV dynamo should output 128 FE/t, got " + machine.activePowerDraw());
            helper.assertTrue(machine.fuelBuffer() > 0L
                            && machine.fuelBuffer() < COAL_FUEL_VALUE,
                    "fuel buffer should be draining, got " + machine.fuelBuffer());
        });

        helper.runAfterDelay(260, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = (AbstractGPPortBE) level.getBlockEntity(itemOut);
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            AbstractGPPortBE dynamoPort = (AbstractGPPortBE) level.getBlockEntity(dynamo);
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(Items.LIGHT_GRAY_DYE),
                    "expected light gray dye, got " + produced);
            helper.assertTrue(input.itemHandler().getStackInSlot(0).isEmpty(),
                    "expected coal to be consumed");
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "fuel buffer should be empty after cycle, got " + machine.fuelBuffer());
            helper.assertTrue(dynamoPort.energyStorage().getEnergyStored() == COAL_FUEL_VALUE,
                    "dynamo should hold the whole fuel value, got "
                            + dynamoPort.energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** ULV 动力仓按 32 FE/t：满仓时不取煤；暂停时缓存不变；补空间后 1 秒内恢复；拆结构不丢缓存与配方；拆主机清空。 */
    @GameTest(template = "empty", timeoutTicks = 220)
    public static void pausesResumesAndPreservesFuelAcrossStructureBreak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        BlockPos brokenPos = xCells.get(6);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.ULV);
        BlockPos itemIn = placePort(level, itemInPos,
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        // 灌满 ULV 动力仓并放入煤：满仓时不应取走煤。
        helper.runAfterDelay(20, () -> {
            AbstractGPPortBE dynamo = (AbstractGPPortBE) level.getBlockEntity(dynamoPos);
            for (int i = 0; i < 100
                    && dynamo.energyStorage().receiveEnergy(1000, false) > 0; i++) {
                // 灌满。
            }
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            input.itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(60, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            helper.assertTrue(!input.itemHandler().getStackInSlot(0).isEmpty(),
                    "full dynamo must not consume fuel");
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "full dynamo must not start a fuel cycle");
            helper.assertTrue(machine.getStatus() != GPHostStatus.PROCESSING
                            && machine.getStatus() != GPHostStatus.PAUSED,
                    "full dynamo should stay idle, got " + machine.getStatus());
            // 只腾出 1 tick 的空间：开始工作 1 tick 后就会再次装满并暂停。
            AbstractGPPortBE dynamo = (AbstractGPPortBE) level.getBlockEntity(dynamoPos);
            dynamo.energyStorage().extractEnergy(32, false);
        });

        long[] pausedBuffer = new long[1];
        helper.runAfterDelay(100, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE input = (AbstractGPPortBE) level.getBlockEntity(itemIn);
            helper.assertTrue(input.itemHandler().getStackInSlot(0).isEmpty(),
                    "coal should be consumed once room appears");
            helper.assertTrue(machine.activePowerDraw().intValue() == 32,
                    "ULV dynamo should output 32 FE/t, got " + machine.activePowerDraw());
            helper.assertTrue(machine.fuelBuffer() > 0L
                            && machine.fuelBuffer() < COAL_FUEL_VALUE,
                    "fuel buffer should hold remaining heat, got " + machine.fuelBuffer());
            helper.assertTrue(machine.getStatus() == GPHostStatus.PAUSED,
                    "full dynamo should pause the generator, got " + machine.getStatus());
            BlockState state = level.getBlockState(master);
            helper.assertTrue(state.getValue(AbstractGPHostBlock.FORMED),
                    "machine must still be formed while paused");
            helper.assertTrue(!state.getValue(AbstractGPHostBlock.CRAFTING),
                    "paused machine should show idle texture (CRAFTING false)");
            pausedBuffer[0] = machine.fuelBuffer();
        });

        // 暂停期间缓存不得变化。
        helper.runAfterDelay(110, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.fuelBuffer() == pausedBuffer[0],
                    "fuel buffer must not change while paused");
            AbstractGPPortBE dynamo = (AbstractGPPortBE) level.getBlockEntity(dynamoPos);
            dynamo.energyStorage().extractEnergy(Integer.MAX_VALUE, false);
        });

        // 腾出空间后最多 1 秒内应恢复工作。
        helper.runAfterDelay(140, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.getStatus() == GPHostStatus.PROCESSING,
                    "generator should resume after room appears, got " + machine.getStatus());
            helper.assertTrue(machine.fuelBuffer() < pausedBuffer[0],
                    "fuel buffer should continue draining after resume");

            long beforeBreak = machine.fuelBuffer();
            level.setBlock(brokenPos, Blocks.AIR.defaultBlockState(), 3);
            machine.refreshStructure();
            helper.assertTrue(machine.getStatus() == GPHostStatus.BROKEN_STRUCTURE,
                    "removing a casing should break the structure");
            helper.assertTrue(machine.fuelBuffer() == beforeBreak,
                    "structure break must preserve the fuel buffer");
            helper.assertTrue(machine.isBusy(),
                    "structure break must preserve the active recipe");
            helper.assertTrue(!level.getBlockState(master)
                            .getValue(AbstractGPHostBlock.FORMED),
                    "broken structure should show unconstructed state");

            level.setBlock(brokenPos,
                    GPStructureBuilder.stateFor(pattern, 'x', Direction.NORTH, false), 3);
            machine.refreshStructure();
            helper.assertTrue(machine.isFormed(), "structure must re-form");

            AbstractGPPortBE dynamo = (AbstractGPPortBE) level.getBlockEntity(dynamoPos);
            dynamo.energyStorage().extractEnergy(Integer.MAX_VALUE, false);

            helper.runAfterDelay(8, () -> {
                AbstractGPHostBE resumed = machine(level, master);
                helper.assertTrue(resumed.fuelBuffer() < beforeBreak,
                        "generator should resume burning after structure re-forms");
                long bufferBeforeRemoval = resumed.fuelBuffer();
                level.removeBlock(master, false);
                helper.assertTrue(resumed.fuelBuffer() == 0L && !resumed.isBusy(),
                        "removing the host must clear fuel buffer and active recipe, left "
                                + bufferBeforeRemoval);
                helper.succeed();
            });
        });
    }

    /** 输入总线频道 1、动力仓频道 2、输出通配：不销毁时不开工；销毁后只消耗燃料，交付走输出总线；关掉输出则余料也消失。 */
    @GameTest(template = "empty", timeoutTicks = 560)
    public static void channelGroupingVoidAndDisabledOutput(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = placePort(level, xCells.get(0),
                GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = placePort(level, xCells.get(1),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        BlockPos itemOutPos = placePort(level, xCells.get(2),
                GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        port(level, itemInPos).setText(GPPortField.CHANNEL, "1");
        port(level, dynamoPos).setText(GPPortField.CHANNEL, "2");

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(80, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(!machine.isBusy() && machine.fuelBuffer() == 0L,
                    "channel 1 group has no dynamo; generator must not start without void");
            helper.assertTrue(!port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "coal must not be consumed while the group has no dynamo");
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_VOID),
                    "void output toggle should apply");
        });

        helper.runAfterDelay(120, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy(), "void output should allow burning in group 1");
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "coal should be consumed once void output is enabled");
            helper.assertTrue(machine.fuelBuffer() > 0L
                            && machine.fuelBuffer() < COAL_FUEL_VALUE,
                    "fuel buffer should be draining at rated power, got " + machine.fuelBuffer());
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 0,
                    "dynamo in channel 2 must not receive energy for channel 1 group");
            helper.assertTrue(port(level, itemOutPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "dye should not be delivered before the fuel cycle ends");
        });

        helper.runAfterDelay(300, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = port(level, itemOutPos);
            ItemStack dye = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(!machine.isBusy() && machine.fuelBuffer() == 0L,
                    "first fuel cycle should have completed");
            helper.assertTrue(dye.is(Items.LIGHT_GRAY_DYE),
                    "wildcard output bus in group 1 should receive dye, got " + dye);
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 0,
                    "channel 2 dynamo must stay empty through the whole cycle");

            output.setEnabled(false);
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            machine.refreshStructure();
        });

        helper.runAfterDelay(520, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = port(level, itemOutPos);
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "machine should keep burning coal when the output bus is disabled and void is on");
            helper.assertTrue(!machine.isBusy() && machine.fuelBuffer() == 0L,
                    "second cycle should finish while output is disabled");
            helper.assertTrue(output.itemHandler().getStackInSlot(0).getCount() == 1,
                    "disabled output bus must not receive a second dye");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 0,
                    "channel 2 dynamo must still receive nothing");
            helper.succeed();
        });
    }

    /** 两个同频道输入总线优先级 1 与 0、无输出、开销毁：先高优先级，耗尽后再用低优先级，一直烧到燃料耗尽。 */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void priorityConsumesHigherInputBusFirst(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        placePort(level, xCells.get(0), GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos highPos = placePort(level, xCells.get(1),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        BlockPos lowPos = placePort(level, xCells.get(2),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        port(level, highPos).setText(GPPortField.PRIORITY, "1");

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_VOID),
                    "void toggle should apply");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, highPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            port(level, lowPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(80, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(port(level, highPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "higher priority input bus should be consumed first");
            helper.assertTrue(port(level, lowPos).itemHandler().getStackInSlot(0).is(Items.COAL),
                    "lower priority input bus should still hold its coal during the first cycle");
            helper.assertTrue(machine.isBusy() && machine.fuelBuffer() > 0L,
                    "generator should be burning the high priority coal");
        });

        helper.runAfterDelay(440, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(port(level, highPos).itemHandler().getStackInSlot(0).isEmpty()
                            && port(level, lowPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "both input buses should be drained in priority order");
            helper.assertTrue(!machine.isBusy() && machine.fuelBuffer() == 0L,
                    "generator should stop after both fuels are exhausted");
            helper.succeed();
        });
    }

    /** 缓存不足 1t 且动力仓能接受 1t：清空缓存后立即接下一份燃料，并补足整 tick 输出。 */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void belowTickBufferChainsNextFuel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = placePort(level, xCells.get(0),
                GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = placePort(level, xCells.get(1),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        BlockPos itemOutPos = placePort(level, xCells.get(2),
                GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 2), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(80, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy(), "first coal cycle should be running");
            IEnergyStorage dynamo = port(level, dynamoPos).energyStorage();
            dynamo.extractEnergy(Integer.MAX_VALUE, false);
            setFuelBuffer(machine, 100L);
        });

        helper.runAfterDelay(81, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 128,
                    "remaining 100 plus 28 from the next fuel should fill one 128 FE tick");
            helper.assertTrue(machine.isBusy(), "next fuel should have been started in the same tick");
            helper.assertTrue(machine.fuelBuffer() == COAL_FUEL_VALUE - 28L,
                    "next fuel buffer should only be reduced by the 28 FE remainder, got "
                            + machine.fuelBuffer());
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "second coal should be consumed immediately");
            helper.assertTrue(port(level, itemOutPos).itemHandler().getStackInSlot(0)
                            .is(Items.LIGHT_GRAY_DYE),
                    "first cycle should deliver its dye when its buffer is cleared");
            helper.succeed();
        });
    }

    /** 缓存不足 1t 且动力仓只能接受缓存：清空缓存并填充动力仓，然后进入暂停；腾出 1t 后恢复。 */
    @GameTest(template = "empty", timeoutTicks = 180)
    public static void partialRoomClearsBufferAndPauses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = placePort(level, xCells.get(0),
                GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = placePort(level, xCells.get(1),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        BlockPos itemOutPos = placePort(level, xCells.get(2),
                GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        int[] capacity = new int[1];
        helper.runAfterDelay(80, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy(), "first coal cycle should be running");
            IEnergyStorage dynamo = port(level, dynamoPos).energyStorage();
            capacity[0] = dynamo.getMaxEnergyStored();
            dynamo.extractEnergy(Integer.MAX_VALUE, false);
            for (int i = 0; i < 1000 && dynamo.receiveEnergy(Integer.MAX_VALUE, false) > 0; i++) {
                // 每次接收按端口速率封顶，循环灌满。
            }
            dynamo.extractEnergy(100, false);
            setFuelBuffer(machine, 100L);
        });

        helper.runAfterDelay(81, () -> {
            AbstractGPHostBE machine = machine(level, master);
            IEnergyStorage dynamo = port(level, dynamoPos).energyStorage();
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "partial-room rule should clear the remaining buffer");
            helper.assertTrue(dynamo.getEnergyStored() == capacity[0],
                    "the cleared buffer should be written into the dynamo");
            helper.assertTrue(!machine.isBusy(),
                    "finishing the cleared cycle should release the active recipe");
            helper.assertTrue(machine.getStatus() == GPHostStatus.PAUSED,
                    "generator should enter pause after draining into a half-full dynamo, got "
                            + machine.getStatus());
            helper.assertTrue(port(level, itemOutPos).itemHandler().getStackInSlot(0)
                            .is(Items.LIGHT_GRAY_DYE),
                    "the cleared cycle should deliver its dye before pausing");

            dynamo.extractEnergy(128, false);
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            machine.refreshStructure();
        });

        helper.runAfterDelay(140, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy(),
                    "generator should resume once a full tick of room exists");
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "resumed generator should consume the next coal");
            helper.assertTrue(machine.fuelBuffer() > 0L
                            && machine.fuelBuffer() < COAL_FUEL_VALUE,
                    "resumed fuel buffer should be draining, got " + machine.fuelBuffer());
            helper.succeed();
        });
    }

    /** 开关机不能清空热值缓存或正在运行的燃料配方。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void togglingRunningKeepsFuelBuffer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        placePort(level, xCells.get(0), GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = placePort(level, xCells.get(1),
                GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, xCells.get(2), GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(70, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy() && machine.fuelBuffer() > 0L,
                    "fuel cycle should be running before toggling");
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING),
                    "running toggle should apply");
            helper.assertTrue(machine.fuelBuffer() > 0L && machine.isBusy(),
                    "turning the machine off must not clear fuel cache or active recipe");

            helper.runAfterDelay(10, () -> {
                AbstractGPHostBE running = machine(level, master);
                helper.assertTrue(running.fuelBuffer() > 0L,
                        "fuel cache should survive being switched off");
                helper.assertTrue(running.handleMenuButton(null,
                                AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING),
                        "running toggle should apply again");
                helper.succeed();
            });
        });
    }

    /** 关机且空闲的主机不进行成型检测与结构自检，重新开机时才刷新结构。 */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void offIdleHostSkipsStructureScan(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        placePort(level, xCells.get(0), GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, xCells.get(1), GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, xCells.get(2), GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING),
                    "running toggle should apply");
            helper.assertTrue(!machine.isRunning(), "host should be switched off");
            level.setBlock(xCells.get(6), Blocks.AIR.defaultBlockState(), 3);
            setScanCountdown(machine, 1);
        });

        helper.runAfterDelay(35, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isFormed(),
                    "off idle host must not run structure checks while its casing is removed");
            helper.assertTrue(!machine.isRunning(), "host should remain off");
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING),
                    "running toggle should apply again");
            helper.assertTrue(!machine.isFormed()
                            && machine.getStatus() == GPHostStatus.BROKEN_STRUCTURE,
                    "turning on should refresh the broken structure, got " + machine.getStatus());
            helper.succeed();
        });
    }

    /** 关机时仍有配方在跑的主机仍会自检并发现结构损坏。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void offHostWithActiveRecipeStillSelfChecks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        placePort(level, xCells.get(0), GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = xCells.get(1);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, xCells.get(2), GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(0, new ItemStack(Items.COAL, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(55, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.isBusy(), "fuel cycle should be running");
            helper.assertTrue(machine.handleMenuButton(null, AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING),
                    "running toggle should apply");
            helper.assertTrue(!machine.isRunning(), "host should be switched off");
            level.setBlock(xCells.get(6), Blocks.AIR.defaultBlockState(), 3);
            setScanCountdown(machine, 1);
        });

        helper.runAfterDelay(75, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(!machine.isFormed()
                            && machine.getStatus() == GPHostStatus.BROKEN_STRUCTURE,
                    "off host with an active recipe must still self-check, got " + machine.getStatus());
            helper.succeed();
        });
    }

    /** 任意非流体桶熔炉燃料都可用，热值按煤炭燃烧时间折算；流体桶改走 1 mB 流体燃料。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void furnaceFuelRecipesScaleFromCoal(GameTestHelper helper) {
        assertFuelRecipe(helper, Items.COAL, 20480L, Items.LIGHT_GRAY_DYE);
        assertFuelRecipe(helper, Items.OAK_PLANKS, 3840L, Items.LIGHT_GRAY_DYE);
        assertFuelRecipe(helper, Items.BLAZE_ROD, 30720L, Items.LIGHT_GRAY_DYE);
        assertFuelRecipe(helper, Items.BAMBOO, 640L, Items.LIGHT_GRAY_DYE);
        helper.assertTrue(GPCoalGeneratorFuel.recipeFor(new ItemStack(Items.DIAMOND)) == null,
                "non-fuel items must not produce a coal generator recipe");
        helper.assertTrue(GPCoalGeneratorFuel.recipeFor(new ItemStack(Items.LAVA_BUCKET)) == null,
                "fluid bucket items must not be item-input fuel");

        boolean listedCoal = false;
        boolean listedLavaBucket = false;
        for (var holder : GPCoalGeneratorFuel.fuelRecipes()) {
            if (!(holder.value() instanceof GPCoalGeneratorRecipe recipe)) {
                continue;
            }
            if (recipe.inputs().getFirst().item() == Items.COAL) {
                listedCoal = true;
            }
            if (recipe.inputs().getFirst().item() == Items.LAVA_BUCKET) {
                listedLavaBucket = true;
            }
        }
        helper.assertTrue(listedCoal && !listedLavaBucket,
                "item fuel pages should include coal and exclude fluid buckets");

        ResourceLocation lavaId = BuiltInRegistries.FLUID.getKey(Fluids.LAVA);
        GPCoalGeneratorRecipe lava =
                GPCoalGeneratorFuel.fluidRecipeFor(lavaId);
        helper.assertTrue(lava != null && lava.fuelValue() == 256L,
                "lava should be 256 FE per 1 mB, got " + lava);
        GPRecipeStack lavaInput = lava.inputs().getFirst();
        helper.assertTrue(lavaInput.kind() == GPRecipeStackKind.FLUID
                        && lavaInput.id().equals(lavaId)
                        && lavaInput.amount() == 1L,
                "fluid fuel recipe input should be 1 mB lava");
        helper.assertTrue(lava.outputs().isEmpty(),
                "fluid fuel should have no default product");
        helper.assertTrue(GPCoalGeneratorFuel.isFluidFuel(lava),
                "lava recipe should be classified as fluid fuel");

        boolean listedLavaFluid = false;
        for (var holder : GPCoalGeneratorFuel.fluidFuelRecipes()) {
            if (!(holder.value() instanceof GPCoalGeneratorRecipe recipe)) {
                continue;
            }
            GPRecipeStack input = recipe.inputs().getFirst();
            if (input.kind() == GPRecipeStackKind.FLUID && input.id().equals(lavaId)) {
                listedLavaFluid = true;
                helper.assertTrue(recipe.fuelValue() == 256L
                                && input.amount() == 1L && recipe.outputs().isEmpty(),
                        "fluid fuel page should show 1 mB lava at 256 FE and no product");
            }
        }
        helper.assertTrue(listedLavaFluid,
                "fluid fuel page list should include lava");

        GPCoalGeneratorRecipe coal = GPCoalGeneratorFuel.recipeFor(new ItemStack(Items.COAL));
        ResourceLocation coalRecipeId = GPCoalGeneratorFuel.recipeIdOf(coal);
        helper.assertTrue(coalRecipeId != null
                        && GPCoalGeneratorFuel.fuelIdOf(coalRecipeId)
                        .equals(BuiltInRegistries.ITEM.getKey(Items.COAL))
                        && GPCoalGeneratorFuel.recipeForId(coalRecipeId) != null,
                "dynamic fuel recipe id should round-trip to the same fuel item");
        ResourceLocation lavaRecipeId = GPCoalGeneratorFuel.recipeIdOf(lava);
        helper.assertTrue(lavaRecipeId != null
                        && lavaRecipeId.equals(GPCoalGeneratorFuel.fluidRecipeId(lavaId))
                        && GPCoalGeneratorFuel.fluidIdOf(lavaRecipeId).equals(lavaId)
                        && GPCoalGeneratorFuel.recipeForId(lavaRecipeId) != null,
                "fluid fuel recipe id should round-trip to the same fluid");
        helper.succeed();
    }

    /** 非煤炭燃料也按动态配方运行，并输出对应的余料。 */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void burnsNonCoalFuel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.OAK_PLANKS, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(120, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = port(level, itemOutPos);
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(Items.LIGHT_GRAY_DYE),
                    "non-coal fuel should output light gray dye, got " + produced);
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "planks should be consumed");
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "fuel buffer should be empty after burning planks");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 3840,
                    "planks should yield 3840 FE, got "
                            + port(level, dynamoPos).energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** 缓存跌破 1 秒输出功时立即检测下一份燃料，把剩余缓存结转到新周期并补到阈值之上。 */
    @GameTest(template = "empty", timeoutTicks = 150)
    public static void refillsGeneratorBufferBelowOneSecond(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.OAK_PLANKS, 2), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(38, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = port(level, itemOutPos);
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "second plank should be consumed as soon as the cache falls below one second");
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(Items.LIGHT_GRAY_DYE) && produced.getCount() == 1,
                    "first fuel cycle should deliver its dye before refilling, got " + produced);
            helper.assertTrue(machine.fuelBuffer() > 2560L,
                    "refilled cache should exceed one second of output, got "
                            + machine.fuelBuffer());
            helper.assertTrue(machine.fuelBufferTotal() == 6272L,
                    "refilled cycle total should include carried cache and new fuel, got "
                            + machine.fuelBufferTotal());
        });

        helper.runAfterDelay(130, () -> {
            AbstractGPHostBE machine = machine(level, master);
            AbstractGPPortBE output = port(level, itemOutPos);
            ItemStack produced = output.itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(Items.LIGHT_GRAY_DYE) && produced.getCount() == 2,
                    "two planks should output two dye, got " + produced);
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "fuel buffer should be empty after both planks");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 7680,
                    "two planks should yield 7680 FE, got "
                            + port(level, dynamoPos).energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** 单份燃料不足 1 秒输出功时，一次燃烧多份补足热值缓存。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void burnsMultipleSmallFuelAtOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.BAMBOO, 4), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(28, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "four bamboo should be consumed at once to reach one second of output");
            helper.assertTrue(machine.fuelBufferTotal() == 2560L,
                    "fuel buffer total should include all four bamboo, got "
                            + machine.fuelBufferTotal());
        });

        helper.runAfterDelay(90, () -> {
            AbstractGPHostBE machine = machine(level, master);
            ItemStack produced = port(level, itemOutPos).itemHandler().getStackInSlot(0);
            helper.assertTrue(produced.is(Items.LIGHT_GRAY_DYE) && produced.getCount() == 4,
                    "four bamboo should output four dye, got " + produced);
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "fuel buffer should be empty after burning four bamboo");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 2560,
                    "four bamboo should yield 2560 FE, got "
                            + port(level, dynamoPos).energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** 多份小燃料仍受输出总线空间限制，只燃烧能放下余料的数量。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void smallFuelCopiesLimitedByOutputSpace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        placePort(level, xCells.get(0), GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemOutPos).itemHandler().insertItem(
                    0, new ItemStack(Items.LIGHT_GRAY_DYE, 63), false);
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.BAMBOO, 4), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(45, () -> {
            AbstractGPHostBE machine = machine(level, master);
            ItemStack remaining = port(level, itemInPos).itemHandler().getStackInSlot(0);
            ItemStack output = port(level, itemOutPos).itemHandler().getStackInSlot(0);
            helper.assertTrue(remaining.getCount() == 3,
                    "only one bamboo should fit in the remaining output space, left " + remaining);
            helper.assertTrue(output.is(Items.LIGHT_GRAY_DYE) && output.getCount() == 64,
                    "output bus should be filled to 64 dye, got " + output);
            helper.assertTrue(machine.fuelBuffer() == 0L && !machine.isBusy(),
                    "one bamboo cycle should finish and stall on the full output bus");
            helper.succeed();
        });
    }

    /** CCA 的 liquid_burning 配方及其它模组追加的同类型配方应成为流体燃料。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void createAdditionLiquidFuelsAreSupported(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        ResourceLocation lavaId = BuiltInRegistries.FLUID.getKey(Fluids.LAVA);
        ResourceLocation bioId = ResourceLocation.fromNamespaceAndPath(
                "createaddition", "bioethanol");
        ResourceLocation seedOilId = ResourceLocation.fromNamespaceAndPath(
                "createaddition", "seed_oil");
        ResourceLocation northstarHydrogenId = ResourceLocation.fromNamespaceAndPath(
                "northstar", "hydrogen");
        ResourceLocation northstarLiquidHydrogenId = ResourceLocation.fromNamespaceAndPath(
                "northstar", "liquid_hydrogen");
        long lavaHeat = -1L;
        long bioHeat = -1L;
        long seedOilHeat = -1L;
        long northstarHydrogenHeat = -1L;
        long northstarLiquidHydrogenHeat = -1L;
        Set<ResourceLocation> fluidFuelIds = new HashSet<>();
        for (var holder : GPCoalGeneratorFuel.fluidFuelRecipes(manager)) {
            if (!(holder.value() instanceof GPCoalGeneratorRecipe recipe)) {
                continue;
            }
            GPRecipeStack input = recipe.inputs().getFirst();
            if (input.kind() != GPRecipeStackKind.FLUID) {
                continue;
            }
            helper.assertTrue(fluidFuelIds.add(input.id()),
                    "fluid fuel should only register once, got duplicate " + input.id());
            var inputFluid = BuiltInRegistries.FLUID.getOptional(input.id()).orElse(null);
            helper.assertTrue(inputFluid == null
                            || GPCoalGeneratorFuel.stillFluid(inputFluid) == inputFluid,
                    "fluid fuel must use the still/source fluid id, got " + input.id());
            if (input.id().equals(lavaId)) {
                lavaHeat = recipe.fuelValue();
            } else if (input.id().equals(bioId)) {
                bioHeat = recipe.fuelValue();
            } else if (input.id().equals(seedOilId)) {
                seedOilHeat = recipe.fuelValue();
            } else if (input.id().equals(northstarHydrogenId)) {
                northstarHydrogenHeat = recipe.fuelValue();
            } else if (input.id().equals(northstarLiquidHydrogenId)) {
                northstarLiquidHydrogenHeat = recipe.fuelValue();
            }
        }
        helper.assertTrue(lavaHeat == 256L,
                "CCA lava should normalize to 256 FE per 1 mB, got " + lavaHeat);
        helper.assertTrue(bioHeat == 1280L,
                "superheated biofuel (20 min x4) should be 1280 FE/mB, got " + bioHeat);
        helper.assertTrue(seedOilHeat == 64L,
                "seed oil (4 min) should scale to 64 FE/mB, got " + seedOilHeat);
        helper.assertTrue(northstarHydrogenHeat == 21L,
                "Northstar-added hydrogen (1600 ticks) should scale to 21 FE/mB, got "
                        + northstarHydrogenHeat);
        helper.assertTrue(northstarLiquidHydrogenHeat == 170L,
                "Northstar superheated liquid hydrogen (3200 ticks x4) should be 170 FE/mB, got "
                        + northstarLiquidHydrogenHeat);

        helper.assertTrue(!fluidFuelIds.contains(ResourceLocation.fromNamespaceAndPath(
                        "createaddition", "flowing_bioethanol")),
                "flowing bioethanol must not be registered separately");
        helper.assertTrue(!fluidFuelIds.contains(ResourceLocation.fromNamespaceAndPath(
                        "minecraft", "flowing_lava")),
                "flowing lava must not be registered separately");
        GPCoalGeneratorRecipe bioRecipe = GPCoalGeneratorFuel.fluidRecipeFor(bioId, manager);
        helper.assertTrue(bioRecipe != null && bioRecipe.fuelValue() == bioHeat
                        && bioRecipe.outputs().isEmpty(),
                "CCA biofuel recipe should resolve with no default product");
        ResourceLocation bioRecipeId = GPCoalGeneratorFuel.fluidRecipeId(bioId);
        helper.assertTrue(GPCoalGeneratorFuel.recipeForId(bioRecipeId, manager) != null,
                "locked synthetic id for a CCA fluid fuel should resolve with recipe manager");
        helper.succeed();
    }

    /** 运行中补足缓存时，一次额外填补一份等于 1 秒输出功的热值，再继续检查直至高于阈值。 */
    @GameTest(template = "empty", timeoutTicks = 180)
    public static void refillAddsOneSecondWorthOfCache(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.BAMBOO, 10), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(40, () -> {
            AbstractGPHostBE machine = machine(level, master);
            ItemStack remaining = port(level, itemInPos).itemHandler().getStackInSlot(0);
            helper.assertTrue(remaining.getCount() == 1,
                    "refill should burn 4 bamboo (2560 FE = one second at HV), left " + remaining);
            helper.assertTrue(machine.fuelBufferTotal() == 4992L,
                    "refilled cache should be carried 2432 + one second 2560, got "
                            + machine.fuelBufferTotal());
            helper.assertTrue(machine.fuelBuffer() > 2560L,
                    "cache should stay above one second after refill, got "
                            + machine.fuelBuffer());
        });

        helper.runAfterDelay(140, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(port(level, itemInPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "all bamboo should eventually be consumed by subsequent refills");
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "balance cache should drain to zero");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 6400,
                    "ten bamboo should yield 6400 FE, got "
                            + port(level, dynamoPos).energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** 流体燃料按每 1 mB 计算，单 mB 热值不足 1 秒输出功时一次燃烧多 mB 填满缓存。 */
    @GameTest(template = "empty", timeoutTicks = 140)
    public static void burnsMultipleLavaMillibucketsAtOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos fluidInPos = xCells.get(1);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, fluidInPos, GPPortKind.FLUID, GPPortMode.INPUT, GPPortTier.LV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            AbstractGPPortBE fluidIn = port(level, fluidInPos);
            int filled = fluidIn.fluidHandler().fill(
                    new FluidStack(Fluids.LAVA, 11), IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(filled == 11,
                    "fluid input hatch should accept 11 mB lava, got " + filled);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(35, () -> {
            AbstractGPHostBE machine = machine(level, master);
            FluidStack left = port(level, fluidInPos).fluidHandler().getFluidInTank(0);
            helper.assertTrue(left.isEmpty(),
                    "HV one-second threshold needs 11 mB lava (2816 FE) in one cycle, left " + left);
            helper.assertTrue(machine.fuelBufferTotal() == 2816L,
                    "11 mB lava should fill the cache to 2816 FE, got "
                            + machine.fuelBufferTotal());
        });

        helper.runAfterDelay(115, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.fuelBuffer() == 0L,
                    "lava cache should fully drain");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 2816,
                    "11 mB lava should yield 2816 FE, got "
                            + port(level, dynamoPos).energyStorage().getEnergyStored());
            helper.succeed();
        });
    }

    /** 装有流体的桶不再能作为物品输入燃料。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void lavaBucketItemIsNotItemFuel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        GPStructurePattern pattern = GPStructureTestSupport.pattern(STRUCTURE);
        BlockPos anchor = anchor(master, pattern);
        List<BlockPos> xCells = new ArrayList<>();
        placeShellStructure(level, pattern, anchor, xCells);

        BlockPos dynamoPos = xCells.get(0);
        BlockPos itemInPos = xCells.get(1);
        BlockPos itemOutPos = xCells.get(2);
        placePort(level, dynamoPos, GPPortKind.ENERGY, GPPortMode.OUTPUT, GPPortTier.HV);
        placePort(level, itemInPos, GPPortKind.ITEM, GPPortMode.INPUT, GPPortTier.LV);
        placePort(level, itemOutPos, GPPortKind.ITEM, GPPortMode.OUTPUT, GPPortTier.ULV);

        helper.runAfterDelay(10, () -> {
            AbstractGPHostBE machine = machine(level, master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            machine.refreshStructure();
        });

        helper.runAfterDelay(20, () -> {
            port(level, itemInPos).itemHandler().insertItem(
                    0, new ItemStack(Items.LAVA_BUCKET, 1), false);
            if (level.getBlockEntity(master) instanceof AbstractGPHostBE machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(80, () -> {
            AbstractGPHostBE machine = machine(level, master);
            ItemStack remaining = port(level, itemInPos).itemHandler().getStackInSlot(0);
            helper.assertTrue(remaining.is(Items.LAVA_BUCKET),
                    "lava bucket must stay unconsumed in the item input, got " + remaining);
            helper.assertTrue(machine.fuelBuffer() == 0L && !machine.isBusy(),
                    "lava bucket must not start a fuel cycle");
            helper.assertTrue(port(level, dynamoPos).energyStorage().getEnergyStored() == 0,
                    "lava bucket item must produce no energy");
            helper.assertTrue(port(level, itemOutPos).itemHandler().getStackInSlot(0).isEmpty(),
                    "lava bucket item must produce no bucket remainder in item output");
            helper.succeed();
        });
    }

    /** 数据包配方覆盖热值并优先于自动生成；禁用配方隐藏页面且不回落到自动生成。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void datapackOverridesAndDisablesFuels(GameTestHelper helper) {
        ResourceLocation coalId = BuiltInRegistries.ITEM.getKey(Items.COAL);
        ResourceLocation lavaId = BuiltInRegistries.FLUID.getKey(Fluids.LAVA);
        var coalInput = GPRecipeStack.anyComponentsItem(coalId, 1L);
        var lavaInput = new GPRecipeStack(GPRecipeStackKind.FLUID, lavaId, 1L, null);
        var coalOverride = new GPCoalGeneratorRecipe(
                List.of(coalInput), List.of(), 1234L, GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
        var lavaOverride = new GPCoalGeneratorRecipe(
                List.of(lavaInput), List.of(), 777L, GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
        List<RecipeHolder<GPRecipe>> overrides = List.of(
                new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(
                        GoldenParadigm.MODID, "test/coal_override"), coalOverride),
                new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(
                        GoldenParadigm.MODID, "test/lava_override"), lavaOverride));
        helper.assertTrue(GPCoalGeneratorFuel.overrideKeys(overrides).size() == 2,
                "override keys should cover both the item and the fluid");

        boolean hasCoalOverride = false;
        int coalPages = 0;
        boolean hasAutoPlanks = false;
        for (var holder : GPCoalGeneratorFuel.fuelRecipes(overrides)) {
            if (!(holder.value() instanceof GPCoalGeneratorRecipe recipe)) {
                continue;
            }
            GPRecipeStack input = recipe.inputs().getFirst();
            if (input.kind() == GPRecipeStackKind.ITEM && input.id().equals(coalId)) {
                coalPages++;
                hasCoalOverride = recipe.fuelValue() == 1234L;
            }
            if (input.kind() == GPRecipeStackKind.ITEM
                    && input.id().equals(BuiltInRegistries.ITEM.getKey(Items.OAK_PLANKS))) {
                hasAutoPlanks = true;
            }
        }
        helper.assertTrue(hasCoalOverride && coalPages == 1 && hasAutoPlanks,
                "pack recipe should replace coal page while planks still falls back to auto");

        boolean hasLavaOverride = false;
        boolean hasAutoLava = false;
        for (var holder : GPCoalGeneratorFuel.fluidFuelRecipes(overrides)) {
            if (!(holder.value() instanceof GPCoalGeneratorRecipe recipe)) {
                continue;
            }
            GPRecipeStack input = recipe.inputs().getFirst();
            if (input.kind() == GPRecipeStackKind.FLUID && input.id().equals(lavaId)) {
                hasLavaOverride = recipe.fuelValue() == 777L;
                hasAutoLava = recipe.fuelValue() == 256L;
            }
        }
        helper.assertTrue(hasLavaOverride && !hasAutoLava,
                "pack recipe should replace lava fluid page");

        var disabledCoal = new GPCoalGeneratorRecipe(
                List.of(coalInput), List.of(), 0L, GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
        var disabledLava = new GPCoalGeneratorRecipe(
                List.of(lavaInput), List.of(), 0L, GPRecipe.ANY_MODE,
                GPRecipeTypes.COAL_GENERATOR.get(), GPRecipeSerializers.COAL_GENERATOR.get());
        List<RecipeHolder<GPRecipe>> disabled = List.of(
                new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(
                        GoldenParadigm.MODID, "test/coal_disabled"), disabledCoal),
                new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(
                        GoldenParadigm.MODID, "test/lava_disabled"), disabledLava));
        for (var holder : GPCoalGeneratorFuel.fuelRecipes(disabled)) {
            if (holder.value() instanceof GPCoalGeneratorRecipe recipe
                    && recipe.inputs().getFirst().kind() == GPRecipeStackKind.ITEM) {
                helper.assertTrue(!recipe.inputs().getFirst().id().equals(coalId),
                        "disabled coal must not fall back to an auto item fuel page");
            }
        }
        for (var holder : GPCoalGeneratorFuel.fluidFuelRecipes(disabled)) {
            if (holder.value() instanceof GPCoalGeneratorRecipe recipe
                    && recipe.inputs().getFirst().kind() == GPRecipeStackKind.FLUID) {
                helper.assertTrue(!recipe.inputs().getFirst().id().equals(lavaId),
                        "disabled lava must not fall back to an auto fluid fuel page");
            }
        }

        var codec = GPRecipeSerializers.COAL_GENERATOR.get().codec().codec();
        var parsedOverride = codec.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"inputs\":[{\"item\":\"minecraft:coal\",\"count\":1}],"
                        + "\"fuel_value\":4321}")).result().orElse(null);
        helper.assertTrue(parsedOverride instanceof GPCoalGeneratorRecipe recipe
                        && recipe.fuelValue() == 4321L,
                "datapack fuel_value should decode as heat override, got " + parsedOverride);
        var parsedDisabled = codec.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"inputs\":[{\"item\":\"minecraft:coal\",\"count\":1}],"
                        + "\"disabled\":true}")).result().orElse(null);
        helper.assertTrue(parsedDisabled instanceof GPCoalGeneratorRecipe recipe
                        && recipe.fuelValue() == 0L,
                "datapack disabled=true should decode as disabled fuel, got " + parsedDisabled);
        helper.succeed();
    }

    private static void assertFuelRecipe(GameTestHelper helper, Item fuel,
                                         long expectedFuelValue, Item expectedOutput) {
        GPCoalGeneratorRecipe recipe = GPCoalGeneratorFuel.recipeFor(new ItemStack(fuel));
        helper.assertTrue(recipe != null, "expected a recipe for " + fuel);
        helper.assertTrue(recipe.fuelValue() == expectedFuelValue,
                "expected fuel value " + expectedFuelValue + " for " + fuel
                        + ", got " + recipe.fuelValue());
        ItemStack output = recipe.outputs().getFirst().toItemStack();
        helper.assertTrue(output.is(expectedOutput),
                "expected output " + expectedOutput + " for " + fuel + ", got " + output);
    }

    private static BlockPos anchor(BlockPos master, GPStructurePattern pattern) {
        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        GPStructureMaster masterCell = pattern.master();
        return GPStructureOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());
    }

    /**
     * 放下除主机外的基础结构（机壳格先放为铜质机壳），并把所有机壳格位置按遍历顺序收集起来。
     */
    private static void placeShellStructure(ServerLevel level, GPStructurePattern pattern,
                                            BlockPos anchor, List<BlockPos> casingCells) {
        Direction forwards = GPStructureOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    } else {
                        BlockState state = GPStructureBuilder.stateFor(
                                pattern, symbol, Direction.NORTH, false);
                        level.setBlock(pos, state, 3);
                        if (symbol == 'x') {
                            casingCells.add(pos);
                        }
                    }
                }
            }
        }
    }

    private static BlockPos placePort(ServerLevel level, BlockPos pos,
                                      GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        level.setBlock(pos, portState(kind, mode, tier), 3);
        return pos;
    }

    private static BlockState portState(GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        Block block = GPBlocks.PORT_BLOCKS.get(kind).get(mode).get(tier).get();
        return block.defaultBlockState()
                .setValue(AbstractGPPortBlock.FACING, Direction.NORTH)
                .setValue(AbstractGPPortBlock.CASING, 0);
    }

    private static AbstractGPHostBE machine(ServerLevel level, BlockPos master) {
        return (AbstractGPHostBE) level.getBlockEntity(master);
    }

    private static AbstractGPPortBE port(ServerLevel level, BlockPos pos) {
        return (AbstractGPPortBE) level.getBlockEntity(pos);
    }

    private static void setFuelBuffer(AbstractGPHostBE machine, long value) {
        try {
            Field field = AbstractGPHostBE.class.getDeclaredField("fuelBuffer");
            field.setAccessible(true);
            field.setLong(machine, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot set fuel buffer", error);
        }
    }

    private static void setScanCountdown(AbstractGPHostBE machine, int value) {
        try {
            Field field = AbstractGPHostBE.class.getDeclaredField("scanCountdown");
            field.setAccessible(true);
            field.setInt(machine, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("cannot set scan countdown", error);
        }
    }
}
