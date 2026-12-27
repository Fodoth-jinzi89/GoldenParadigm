package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 能量端口主动/被动输出行为测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPPortEnergyGameTests {

    private GPPortEnergyGameTests() {
    }

    /** 主动动力仓向正面邻居推送能量；切回被动后不再推送且保留自身电量。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void activeOutputPushesToNeighborFront(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos outputPos = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos neighborPos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(outputPos, portState(GPPortMode.OUTPUT)
                .setValue(AbstractGPPortBlock.FACING, Direction.EAST), 3);
        level.setBlock(neighborPos, portState(GPPortMode.INPUT)
                .setValue(AbstractGPPortBlock.FACING, Direction.WEST), 3);

        AbstractGPPortBE output = (AbstractGPPortBE) level.getBlockEntity(outputPos);
        AbstractGPPortBE neighbor = (AbstractGPPortBE) level.getBlockEntity(neighborPos);
        helper.assertTrue(output != null && neighbor != null, "energy port block entities missing");
        helper.assertTrue(charge(output, 64) == 64,
                "output port should accept a charge for the test");

        helper.runAfterDelay(5, () -> {
            int received = neighbor.energyStorage().getEnergyStored();
            helper.assertTrue(received > 0,
                    "active output port should push energy into its front neighbor, got " + received);
            neighbor.energyStorage().extractEnergy(Integer.MAX_VALUE, false);
            output.energyStorage().extractEnergy(Integer.MAX_VALUE, false);
            output.toggleActive();
            helper.assertTrue(!output.isActive(), "toggle should switch the port to passive");
            helper.assertTrue(charge(output, 64) == 64,
                    "output port should accept another charge for the passive check");

            helper.runAfterDelay(5, () -> {
                helper.assertTrue(neighbor.energyStorage().getEnergyStored() == 0,
                        "passive output port must not push, neighbor holds "
                                + neighbor.energyStorage().getEnergyStored());
                helper.assertTrue(output.energyStorage().getEnergyStored() == 64,
                        "passive output port should retain its charge, holds "
                                + output.energyStorage().getEnergyStored());
                helper.succeed();
            });
        });
    }

    private static int charge(AbstractGPPortBE port, int amount) {
        int total = 0;
        for (int i = 0; i < 100 && total < amount; i++) {
            total += port.energyStorage().receiveEnergy(amount - total, false);
        }
        return total;
    }

    private static BlockState portState(GPPortMode mode) {
        Block block = GPBlocks.PORT_BLOCKS.get(GPPortKind.ENERGY).get(mode).get(GPPortTier.ULV).get();
        return block.defaultBlockState().setValue(AbstractGPPortBlock.CASING, 0);
    }
}
