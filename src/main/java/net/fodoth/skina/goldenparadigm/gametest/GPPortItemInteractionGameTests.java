package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBlock;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortTier;
import net.fodoth.skina.goldenparadigm.impl.common.port.GPPortMenu;
import net.fodoth.skina.goldenparadigm.registry.GPBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 端口窗口里的物品转移、鼠标拾取与放置。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPPortItemInteractionGameTests {

    private GPPortItemInteractionGameTests() {
    }

    /** 背包 shift 点击能转入物品输入总线与通用总成。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void playerShiftClickTransfersIntoInputPorts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        BlockPos itemPos = helper.absolutePos(new BlockPos(1, 2, 2));
        level.setBlock(itemPos, portState(GPPortKind.ITEM, GPPortMode.INPUT,
                GPPortTier.ULV), 3);
        AbstractGPPortBE itemPort = port(level, itemPos);
        GPPortMenu itemMenu = new GPPortMenu(0, player.getInventory(),
                itemPos, GPPortKind.ITEM, itemPort.itemHandler().getSlots());

        player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        helper.assertTrue(!itemMenu.quickMoveStack(player, 29).isEmpty(),
                "shift click from player inventory should be handled");
        helper.assertTrue(itemPort.itemHandler().getStackInSlot(0).is(Items.IRON_INGOT)
                        && itemPort.itemHandler().getStackInSlot(0).getCount() == 10,
                "input bus should receive the stack, got "
                        + itemPort.itemHandler().getStackInSlot(0));
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(),
                "player slot should be emptied after the transfer");

        BlockPos generalPos = helper.absolutePos(new BlockPos(3, 2, 2));
        level.setBlock(generalPos, portState(GPPortKind.GENERAL, GPPortMode.INPUT,
                GPPortTier.ULV), 3);
        AbstractGPPortBE generalPort = port(level, generalPos);
        GPPortMenu generalMenu = new GPPortMenu(0, player.getInventory(),
                generalPos, GPPortKind.GENERAL, generalPort.itemHandler().getSlots());
        player.getInventory().setItem(1, new ItemStack(Items.GOLD_INGOT, 6));
        helper.assertTrue(!generalMenu.quickMoveStack(player, 30).isEmpty(),
                "shift click into the general input should be handled");
        helper.assertTrue(countItems(generalPort, Items.GOLD_INGOT) == 6,
                "general input should receive the stack, got "
                        + countItems(generalPort, Items.GOLD_INGOT));
        helper.assertTrue(player.getInventory().getItem(1).isEmpty(),
                "player slot should be emptied after general transfer");
        helper.succeed();
    }

    /** 输入总线支持光标左键拾取、空网格放置、右键放一个以及不同物品交换。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void inputPortSupportsCursorPickupAndPlacement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos, portState(GPPortKind.ITEM, GPPortMode.INPUT,
                GPPortTier.ULV), 3);
        AbstractGPPortBE port = port(level, pos);
        GPPortMenu menu = new GPPortMenu(0, player.getInventory(),
                pos, GPPortKind.ITEM, port.itemHandler().getSlots());
        port.itemHandler().insertItem(0, new ItemStack(Items.IRON_INGOT, 10), false);

        helper.assertTrue(menu.clickPortItem(player, 0, 0, false),
                "left click on port stack should pick it up");
        helper.assertTrue(menu.getCarried().is(Items.IRON_INGOT)
                        && menu.getCarried().getCount() == 10,
                "cursor should hold the whole stack, got " + menu.getCarried());
        helper.assertTrue(port.itemHandler().getStackInSlot(0).isEmpty(),
                "port slot should be empty after pickup");

        helper.assertTrue(menu.clickPortItem(player, -1, 0, false),
                "left click on an empty grid cell should place the carried stack");
        helper.assertTrue(port.itemHandler().getStackInSlot(0).is(Items.IRON_INGOT)
                        && port.itemHandler().getStackInSlot(0).getCount() == 10,
                "empty grid placement should insert the whole carried stack");
        helper.assertTrue(menu.getCarried().isEmpty(), "cursor should be empty after placing");

        helper.assertTrue(menu.clickPortItem(player, 0, 0, false),
                "left click should pick the stack up again");
        helper.assertTrue(menu.clickPortItem(player, -1, 1, false),
                "right click on an empty grid cell should place exactly one item");
        helper.assertTrue(port.itemHandler().getStackInSlot(0).getCount() == 1,
                "port should receive exactly one item");
        helper.assertTrue(menu.getCarried().getCount() == 9,
                "cursor should keep the remaining nine items, got " + menu.getCarried());

        helper.assertTrue(menu.clickPortItem(player, 0, 0, false),
                "left click on the same item should merge the carried stack");
        helper.assertTrue(port.itemHandler().getStackInSlot(0).getCount() == 10,
                "iron stack should be merged back to ten");
        helper.assertTrue(menu.getCarried().isEmpty(), "cursor should be empty after merging");

        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 5));
        helper.assertTrue(menu.clickPortItem(player, 0, 0, false),
                "left click with a different item should swap with the port slot");
        helper.assertTrue(port.itemHandler().getStackInSlot(0).is(Items.GOLD_INGOT)
                        && port.itemHandler().getStackInSlot(0).getCount() == 5,
                "port slot should now hold the carried gold");
        helper.assertTrue(menu.getCarried().is(Items.IRON_INGOT)
                        && menu.getCarried().getCount() == 10,
                "cursor should receive the swapped iron stack, got " + menu.getCarried());
        helper.succeed();
    }

    /** 输出总线左键取整堆、右键取一半且最多 32；shift 点击转进背包，总成同样支持。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void outputAndGeneralSupportShiftAndMousePickup(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos outputPos = helper.absolutePos(new BlockPos(1, 2, 2));
        level.setBlock(outputPos, portState(GPPortKind.ITEM, GPPortMode.OUTPUT,
                GPPortTier.LV), 3);
        AbstractGPPortBE output = port(level, outputPos);
        GPPortMenu menu = new GPPortMenu(0, player.getInventory(),
                outputPos, GPPortKind.ITEM, output.itemHandler().getSlots());
        output.itemHandler().insertItem(0, new ItemStack(Items.DIAMOND, 128), false);

        helper.assertTrue(menu.clickPortItem(player, 0, 1, false),
                "right click on output stack should pick up half");
        helper.assertTrue(menu.getCarried().is(Items.DIAMOND)
                        && menu.getCarried().getCount() == 32,
                "right click should take at most 32 items, got " + menu.getCarried());
        helper.assertTrue(output.itemHandler().getStackInSlot(0).getCount() == 96,
                "output slot should keep the other 96 items, got "
                        + output.itemHandler().getStackInSlot(0).getCount());

        menu.setCarried(ItemStack.EMPTY);
        helper.assertTrue(menu.clickPortItem(player, 0, 0, false),
                "left click on output stack should pick up the whole stack");
        helper.assertTrue(menu.getCarried().is(Items.DIAMOND)
                        && menu.getCarried().getCount() == 96,
                "left click should take the whole stack, got " + menu.getCarried());
        helper.assertTrue(output.itemHandler().getStackInSlot(0).isEmpty(),
                "output slot should be empty after full pickup");

        menu.setCarried(ItemStack.EMPTY);
        output.itemHandler().insertItem(0, new ItemStack(Items.DIAMOND, 64), false);
        helper.assertTrue(menu.clickPortItem(player, 0, 0, true),
                "shift click on output stack should move it into the inventory");
        helper.assertTrue(output.itemHandler().getStackInSlot(0).isEmpty(),
                "output slot should be empty after shift click");
        helper.assertTrue(countInventory(player, Items.DIAMOND) == 64,
                "inventory should receive the output stack, got "
                        + countInventory(player, Items.DIAMOND));

        // 超过单格上限的堆叠（总成/高等级总线）一次 shift 应搬完到背包多个格子里。
        helper.assertTrue(output.itemHandler().insertItem(0,
                        new ItemStack(Items.DIAMOND, 128), false).isEmpty(),
                "LV output should accept a 128 stack");
        player.getInventory().clearContent();
        menu.setCarried(ItemStack.EMPTY);
        helper.assertTrue(menu.clickPortItem(player, 0, 0, true),
                "shift click should drain a stack larger than one inventory slot");
        helper.assertTrue(output.itemHandler().getStackInSlot(0).isEmpty(),
                "output slot should be empty after draining the enlarged stack");
        helper.assertTrue(countInventory(player, Items.DIAMOND) == 128,
                "inventory should receive all 128 diamonds, got "
                        + countInventory(player, Items.DIAMOND));

        BlockPos generalPos = helper.absolutePos(new BlockPos(3, 2, 2));
        level.setBlock(generalPos, portState(GPPortKind.GENERAL, GPPortMode.OUTPUT,
                GPPortTier.ULV), 3);
        AbstractGPPortBE general = port(level, generalPos);
        GPPortMenu generalMenu = new GPPortMenu(0, player.getInventory(),
                generalPos, GPPortKind.GENERAL, general.itemHandler().getSlots());
        general.itemHandler().insertItem(0, new ItemStack(Items.COAL, 32), false);
        int before = countInventory(player, Items.COAL);
        helper.assertTrue(generalMenu.clickPortItem(player, 0, 0, true),
                "shift click on general output stack should move it into the inventory");
        helper.assertTrue(countInventory(player, Items.COAL) == before + 32,
                "general output shift should add coal to inventory");
        helper.assertTrue(countItems(general, Items.COAL) == 0,
                "general output slot should be empty after shift");
        helper.succeed();
    }

    /** 输出总线与输出总成也支持光标手动放入以及背包 shift 转入。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void outputAndGeneralAcceptManualInsertion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        BlockPos outputPos = helper.absolutePos(new BlockPos(1, 2, 2));
        level.setBlock(outputPos, portState(GPPortKind.ITEM, GPPortMode.OUTPUT,
                GPPortTier.LV), 3);
        AbstractGPPortBE output = port(level, outputPos);
        GPPortMenu menu = new GPPortMenu(0, player.getInventory(),
                outputPos, GPPortKind.ITEM, output.itemHandler().getSlots());

        menu.setCarried(new ItemStack(Items.IRON_INGOT, 12));
        helper.assertTrue(menu.clickPortItem(player, -1, 0, false),
                "placing carried items into an empty output grid should work");
        helper.assertTrue(countItems(output, Items.IRON_INGOT) == 12,
                "output bus should receive the placed stack, got "
                        + countItems(output, Items.IRON_INGOT));
        helper.assertTrue(menu.getCarried().isEmpty(),
                "cursor should be empty after placing into output bus");

        player.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
        helper.assertTrue(!menu.quickMoveStack(player, 29).isEmpty(),
                "shift click into the output bus should be handled");
        helper.assertTrue(countItems(output, Items.GOLD_INGOT) == 5,
                "output bus should receive shift-clicked items, got "
                        + countItems(output, Items.GOLD_INGOT));
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(),
                "player slot should be emptied after shift into output bus");

        BlockPos generalPos = helper.absolutePos(new BlockPos(3, 2, 2));
        level.setBlock(generalPos, portState(GPPortKind.GENERAL, GPPortMode.OUTPUT,
                GPPortTier.ULV), 3);
        AbstractGPPortBE general = port(level, generalPos);
        GPPortMenu generalMenu = new GPPortMenu(0, player.getInventory(),
                generalPos, GPPortKind.GENERAL, general.itemHandler().getSlots());

        generalMenu.setCarried(new ItemStack(Items.COAL, 7));
        helper.assertTrue(generalMenu.clickPortItem(player, -1, 1, false),
                "right click on an empty general output cell should place one item");
        helper.assertTrue(countItems(general, Items.COAL) == 1,
                "general output should receive exactly one placed item, got "
                        + countItems(general, Items.COAL));
        helper.assertTrue(generalMenu.getCarried().getCount() == 6,
                "cursor should keep the remaining stack after right click placement");

        player.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 4));
        helper.assertTrue(!generalMenu.quickMoveStack(player, 30).isEmpty(),
                "shift click into the general output should be handled");
        helper.assertTrue(countItems(general, Items.IRON_INGOT) == 4,
                "general output should receive shift-clicked items, got "
                        + countItems(general, Items.IRON_INGOT));
        helper.succeed();
    }

    private static AbstractGPPortBE port(ServerLevel level, BlockPos pos) {
        return (AbstractGPPortBE) level.getBlockEntity(pos);
    }

    private static int countItems(AbstractGPPortBE port, Item item) {
        int total = 0;
        for (int slot = 0; slot < port.itemHandler().getSlots(); slot++) {
            ItemStack stack = port.itemHandler().getStackInSlot(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countInventory(Player player, Item item) {
        int total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static BlockState portState(GPPortKind kind, GPPortMode mode, GPPortTier tier) {
        Block block = GPBlocks.PORT_BLOCKS.get(kind).get(mode).get(tier).get();
        return block.defaultBlockState().setValue(AbstractGPPortBlock.CASING, 0);
    }
}
