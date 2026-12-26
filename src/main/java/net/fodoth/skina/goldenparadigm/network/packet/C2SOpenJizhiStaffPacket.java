package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffMenu;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** 客户端请求打开建筑手杖界面（服务端打开对应菜单，客户端由菜单类型创建界面）。 */
public record C2SOpenJizhiStaffPacket(boolean offhand) implements CustomPacketPayload {

    public static final Type<C2SOpenJizhiStaffPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "open_jizhi_staff"));

    public static final StreamCodec<FriendlyByteBuf, C2SOpenJizhiStaffPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> buffer.writeBoolean(packet.offhand()),
                    buffer -> new C2SOpenJizhiStaffPacket(buffer.readBoolean()));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SOpenJizhiStaffPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            InteractionHand hand = packet.offhand()
                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            if (!player.getItemInHand(hand).is(GPItems.JIZHI_STAFF.get())) {
                return;
            }
            player.openMenu(new SimpleMenuProvider(
                    (containerId, inventory, p) ->
                            new GPJizhiStaffMenu(containerId, inventory, hand),
                    Component.translatable("gui.goldenparadigm.jizhi_staff.select_placement")),
                    buffer -> buffer.writeBoolean(packet.offhand()));
        });
    }
}
