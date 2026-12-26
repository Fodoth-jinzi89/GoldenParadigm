package net.fodoth.skina.goldenparadigm.impl.client.projector;

import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetProjectorDataPacket;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;

/** 结构页“拷贝至投影仪”按钮的客户端入口。 */
public final class GPProjectorCopy {

    private GPProjectorCopy() {
    }

    /**
     * 把结构页当前等级与方块替换状态写进主手投影仪，并同步给服务端供一键建造读取。
     * 主手不是投影仪时什么也不做。
     */
    public static void copyToHeld(ResourceLocation structure, int tier, String titleKey,
                                  Map<BlockPos, Block> edits) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.is(GPItems.PROJECTOR.get())) {
            return;
        }
        GPProjectorItem.CopiedStructure copied =
                new GPProjectorItem.CopiedStructure(structure, tier, titleKey, edits);
        GPProjectorItem.setCopiedStructure(held, copied);
        PacketDistributor.sendToServer(C2SSetProjectorDataPacket.of(copied));
        player.displayClientMessage(
                Component.translatable("message.goldenparadigm.projector.copied")
                        .withStyle(ChatFormatting.WHITE)
                        .append(Component.translatable(titleKey).withStyle(ChatFormatting.GOLD)),
                false);
    }
}
