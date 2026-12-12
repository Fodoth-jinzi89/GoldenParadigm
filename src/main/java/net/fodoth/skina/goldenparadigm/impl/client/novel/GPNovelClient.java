package net.fodoth.skina.goldenparadigm.impl.client.novel;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBooks;
import net.fodoth.skina.goldenparadigm.api.novel.gui.GPNovelScreen;
import net.fodoth.skina.goldenparadigm.impl.common.novel.GPNovelBookItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 小说书的客户端右键入口。
 *
 * <p>书是纯客户端内容，所以不经过菜单与数据包：右键时直接查 {@link GPNovelBooks} 并开窗。
 * 对着空气和对着方块都会处理，前者是 {@code RightClickItem}，后者是 {@code RightClickBlock}。</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class GPNovelClient {

    private GPNovelClient() {
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof GPNovelBookItem)) {
            return;
        }
        event.setCanceled(true);
        open(event.getEntity(), GPNovelBookItem.getNovelId(event.getItemStack()));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof GPNovelBookItem)) {
            return;
        }
        event.setCanceled(true);
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        open(event.getEntity(), GPNovelBookItem.getNovelId(stack));
    }

    private static void open(Player player, ResourceLocation novelId) {
        if (novelId == null) {
            player.displayClientMessage(Component.translatable(
                            "message.goldenparadigm.novel.missing", "?")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        GPNovelBook book = GPNovelBooks.get(novelId);
        if (book == null) {
            player.displayClientMessage(Component.translatable(
                            "message.goldenparadigm.novel.missing", novelId.toString())
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        GPNovelScreen.open(book);
    }
}
