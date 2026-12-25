package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** 客户端把工具栏上的模式开关写入对应手上的手杖。 */
public record C2SSetToolModePacket(GPJizhiStaffItem.Toggle toggle, boolean value, boolean offhand)
        implements CustomPacketPayload {

    public static final Type<C2SSetToolModePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "set_tool_mode"));

    public static final StreamCodec<FriendlyByteBuf, C2SSetToolModePacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeEnum(packet.toggle());
                        buffer.writeBoolean(packet.value());
                        buffer.writeBoolean(packet.offhand());
                    },
                    buffer -> new C2SSetToolModePacket(
                            buffer.readEnum(GPJizhiStaffItem.Toggle.class),
                            buffer.readBoolean(),
                            buffer.readBoolean()));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SSetToolModePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            InteractionHand hand = packet.offhand()
                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack staff = player.getItemInHand(hand);
            if (!staff.is(GPItems.JIZHI_STAFF.get())) {
                return;
            }
            GPJizhiStaffItem.setEnabled(staff, packet.toggle(), packet.value());
            player.containerMenu.broadcastChanges();
        });
    }
}
