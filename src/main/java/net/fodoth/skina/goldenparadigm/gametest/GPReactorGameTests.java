package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.GPBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockOrientation;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPattern;
import net.fodoth.skina.goldenparadigm.multiblock.api.MultiblockPatterns;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortMode;
import net.fodoth.skina.goldenparadigm.multiblock.api.PortTier;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPCoilBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPMachineBlock;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPMachineBlockEntity;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPReactorMultiblock;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlock;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 基础反应釜的正式游戏内测试。 */
@SuppressWarnings("ALL")
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPReactorGameTests {

    private static final BlockPos MASTER_RELATIVE = new BlockPos(1, 1, 1);

    private GPReactorGameTests() {
    }

    /** 专用端口 + 默认 mode（通配），验证默认端口也能跑显式模式的配方。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void buildsAndRunsGoldFromIron(GameTestHelper helper) {
        runReactor(helper, false);
    }

    /** 只用通用总成供电/进料/出料，验证总成的能量确实被主机读到。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void runsOnGeneralAssemblyOnly(GameTestHelper helper) {
        runReactor(helper, true);
    }

    private static void runReactor(GameTestHelper helper, boolean general) {
        ServerLevel level = helper.getLevel();
        BlockPos master = helper.absolutePos(MASTER_RELATIVE);
        MultiblockPattern pattern = MultiblockPatterns.layout(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "chemical_reactor"));
        helper.assertTrue(pattern != null, "chemical_reactor structure must be loaded");

        Direction forwards = MultiblockOrientation.patternForwards(Direction.NORTH);
        Direction up = Direction.UP;
        MultiblockPattern.Master masterCell = pattern.master();
        BlockPos anchor = MultiblockOrientation.frontTopLeft(master, forwards, up, false,
                masterCell.column(), pattern.height() - 1 - masterCell.layer(),
                pattern.depth() - 1 - masterCell.row());

        BlockPos[] ports = new BlockPos[5];
        int portIndex = 0;
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockPos pos = MultiblockOrientation.cell(anchor, forwards, up, false,
                            pattern.height(), pattern.depth(), column, layer, row);
                    if (pattern.isWildcard(symbol)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    } else if (symbol == 'a') {
                        level.setBlock(pos, controllerState(), 3);
                    } else if (symbol == 'b') {
                        level.setBlock(pos, GPMultiblockBlocks.COIL_COPPER.get().defaultBlockState()
                                .setValue(GPCoilBlock.LIT, false), 3);
                    } else if (portIndex < 5) {
                        PortKind kind = general
                                ? PortKind.GENERAL
                                : switch (portIndex) {
                                    case 0, 3 -> PortKind.ITEM;
                                    case 1, 4 -> PortKind.FLUID;
                                    default -> PortKind.ENERGY;
                                };
                        PortMode mode = portIndex < 3 ? PortMode.INPUT : PortMode.OUTPUT;
                        PortTier tier = general ? PortTier.MV : PortTier.ULV;
                        Block block = GPMultiblockBlocks.PORT_BLOCKS.get(kind)
                                .get(mode).get(tier).get();
                        level.setBlock(pos, portState(block), 3);
                        ports[portIndex] = pos;
                        portIndex++;
                    } else {
                        level.setBlock(pos, GPBlocks.CASINGS.get("shell_pe").get().defaultBlockState(), 3);
                    }
                }
            }
        }

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(level.getBlockEntity(master) instanceof GPMachineBlockEntity,
                    "controller block entity must exist");
            GPMachineBlockEntity machine = (GPMachineBlockEntity) level.getBlockEntity(master);
            helper.assertTrue(machine.formStructure(null), "structure must form");
            helper.assertTrue(machine.isFormed(), "machine must report formed");
            machine.refreshStructure();
        });

        long[] waterBefore = new long[1];
        helper.runAfterDelay(20, () -> {
            GPPortBlockEntity itemIn = (GPPortBlockEntity) level.getBlockEntity(ports[0]);
            GPPortBlockEntity fluidIn = (GPPortBlockEntity) level.getBlockEntity(ports[1]);
            GPPortBlockEntity energyIn = (GPPortBlockEntity) level.getBlockEntity(ports[2]);
            itemIn.itemHandler().insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false);
            // 总成按格分配容量，单次 fill 可能只进一部分；补到 1000 mB 为止。
            for (int i = 0; i < 20; i++) {
                if (fluidIn.fluidHandler().fill(new FluidStack(Fluids.WATER, 1000),
                        IFluidHandler.FluidAction.EXECUTE) <= 0) {
                    break;
                }
            }
            waterBefore[0] = totalFluid(fluidIn, general, Fluids.WATER);
            for (int i = 0; i < 200 && energyIn.energyStorage().receiveEnergy(100000, false) > 0; i++) {
                // 每次只接收 transfer，循环灌满。
            }
            if (level.getBlockEntity(master) instanceof GPMachineBlockEntity machine) {
                machine.refreshStructure();
            }
        });

        helper.runAfterDelay(150, () -> {
            ItemStack item = firstItem(level, ports, general);
            FluidStack fluid = firstFluid(level, ports, general, Fluids.LAVA);
            helper.assertTrue(item.is(Items.GOLD_INGOT), "expected gold ingot, got " + item);
            helper.assertTrue(fluid.getFluid() == Fluids.LAVA && fluid.getAmount() == 500,
                    "expected 500 mB lava, got " + fluid);
            // 跨格扣水：总成把水拆在多个格里，消耗必须把 1000 mB 全部扣掉。
            GPPortBlockEntity fluidIn = (GPPortBlockEntity) level.getBlockEntity(ports[1]);
            long left = totalFluid(fluidIn, general, Fluids.WATER);
            helper.assertTrue(left == waterBefore[0] - 1000,
                    "expected 1000 mB water consumed, before=" + waterBefore[0]
                            + " left=" + left);
            helper.succeed();
        });
    }

    private static long totalFluid(GPPortBlockEntity port, boolean general,
                                   net.minecraft.world.level.material.Fluid wanted) {
        IFluidHandler handler = general ? port.generalStorage().fluids() : port.fluidHandler();
        if (handler == null) {
            return 0L;
        }
        long total = 0L;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack stack = handler.getFluidInTank(tank);
            if (stack.getFluid() == wanted) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private static ItemStack firstItem(ServerLevel level, BlockPos[] ports, boolean general) {
        for (int index = 3; index < ports.length; index++) {
            if (!(level.getBlockEntity(ports[index]) instanceof GPPortBlockEntity port)) {
                continue;
            }
            if (!general) {
                if (port.itemHandler() == null) {
                    continue;
                }
                ItemStack stack = port.itemHandler().getStackInSlot(0);
                if (!stack.isEmpty()) {
                    return stack;
                }
                continue;
            }
            var handler = port.generalStorage().items();
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                if (!handler.getStackInSlot(slot).isEmpty()) {
                    return handler.getStackInSlot(slot);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static FluidStack firstFluid(ServerLevel level, BlockPos[] ports, boolean general,
                                         net.minecraft.world.level.material.Fluid wanted) {
        for (int index = 3; index < ports.length; index++) {
            if (!(level.getBlockEntity(ports[index]) instanceof GPPortBlockEntity port)) {
                continue;
            }
            IFluidHandler handler = general ? port.generalStorage().fluids() : port.fluidHandler();
            if (handler == null) {
                continue;
            }
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack stack = handler.getFluidInTank(tank);
                if (stack.getFluid() == wanted) {
                    return stack;
                }
            }
        }
        return FluidStack.EMPTY;
    }

    private static BlockState controllerState() {
        return GPReactorMultiblock.MACHINE.get().defaultBlockState()
                .setValue(GPMachineBlock.FACING, Direction.NORTH)
                .setValue(GPMachineBlock.MIRRORED, false)
                .setValue(GPMachineBlock.ROLL, 0)
                .setValue(GPMachineBlock.FORMED, false);
    }

    private static BlockState portState(Block block) {
        return block.defaultBlockState()
                .setValue(GPPortBlock.FACING, Direction.NORTH)
                .setValue(GPPortBlock.CASING, 0);
    }
}
