package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPStructureReplaceGameTests {

    private GPStructureReplaceGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void replacingPortTierUpdatesCasing(GameTestHelper helper) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                GoldenParadigm.MODID, "chemical_reactor");
        GPStructureModel model = GPStructureTestSupport.model(id);
        BlockPos pos = null;
        AbstractGPPortBlock first = null;
        AbstractGPPortBlock second = null;
        for (GPStructureModel.Cell cell : model.cells()) {
            AbstractGPPortBlock previous = null;
            for (ItemStack stack : cell.candidates()) {
                if (!(stack.getItem() instanceof BlockItem item)
                        || !(item.getBlock() instanceof AbstractGPPortBlock port)) {
                    continue;
                }
                if (previous == null) {
                    previous = port;
                    continue;
                }
                if (port.kind() == previous.kind() && port.mode() == previous.mode()
                        && port != previous) {
                    pos = cell.pos();
                    first = previous;
                    second = port;
                    break;
                }
            }
            if (pos != null) {
                break;
            }
        }
        if (pos == null) {
            helper.fail("no cell with two tiers of the same port family");
            return;
        }
        if (!model.replace(pos, first) || !model.replace(pos, second)) {
            helper.fail("consecutive replacements failed");
            return;
        }
        GPStructureModel.Cell replaced = null;
        for (GPStructureModel.Cell cell : model.cells()) {
            if (cell.pos().equals(pos)) {
                replaced = cell;
                break;
            }
        }
        if (replaced == null || replaced.state().getBlock() != second) {
            helper.fail("model did not keep the second port block");
            return;
        }
        int expected = second.defaultBlockState().getValue(AbstractGPPortBlock.CASING);
        int actual = replaced.state().getValue(AbstractGPPortBlock.CASING);
        if (actual != expected) {
            helper.fail("port casing stayed at " + actual + " instead of " + expected);
            return;
        }
        helper.succeed();
    }
}
