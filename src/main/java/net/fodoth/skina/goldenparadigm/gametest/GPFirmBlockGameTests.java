package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** 坚固浮空/垫脚方块对凋灵与末影龙破坏的免疫测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPFirmBlockGameTests {

    private GPFirmBlockGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void firmBlocksResistBossDestruction(GameTestHelper helper) {
        for (Block block : List.of(
                GPBlocks.AIRSTONE_FIRM.get(),
                GPBlocks.STEPSTONE_FIRM.get())) {
            BlockState state = block.defaultBlockState();
            helper.assertTrue(state.is(BlockTags.WITHER_IMMUNE),
                    block.getDescriptionId() + " must be in minecraft:wither_immune");
            helper.assertTrue(state.is(BlockTags.DRAGON_IMMUNE),
                    block.getDescriptionId() + " must be in minecraft:dragon_immune");
        }
        for (Block block : List.of(
                GPBlocks.AIRSTONE.get(),
                GPBlocks.STEPSTONE.get(),
                GPBlocks.AIRSTONE_FRAGILE.get(),
                GPBlocks.STEPSTONE_FRAGILE.get())) {
            BlockState state = block.defaultBlockState();
            helper.assertTrue(!state.is(BlockTags.WITHER_IMMUNE),
                    block.getDescriptionId() + " should not be wither immune");
            helper.assertTrue(!state.is(BlockTags.DRAGON_IMMUNE),
                    block.getDescriptionId() + " should not be dragon immune");
        }
        helper.succeed();
    }
}
