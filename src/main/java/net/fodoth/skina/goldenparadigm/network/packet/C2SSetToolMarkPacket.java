package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.tool.GPJizhiStaffItem;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 客户端把工具栏中选中的放置对象写入对应手上的手杖。 */
public record C2SSetToolMarkPacket(@Nullable ResourceLocation item, boolean offhand)
        implements CustomPacketPayload {

    public static final Type<C2SSetToolMarkPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "set_tool_mark"));

    public static final StreamCodec<FriendlyByteBuf, C2SSetToolMarkPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull C2SSetToolMarkPacket decode(FriendlyByteBuf buffer) {
                    ResourceLocation item = buffer.readBoolean()
                            ? buffer.readResourceLocation()
                            : null;
                    return new C2SSetToolMarkPacket(item, buffer.readBoolean());
                }

                @Override
                public void encode(FriendlyByteBuf buffer, C2SSetToolMarkPacket packet) {
                    buffer.writeBoolean(packet.item() != null);
                    if (packet.item() != null) {
                        buffer.writeResourceLocation(packet.item());
                    }
                    buffer.writeBoolean(packet.offhand());
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SSetToolMarkPacket packet, IPayloadContext context) {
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
            Item item = null;
            if (packet.item() != null) {
                item = BuiltInRegistries.ITEM.getOptional(packet.item()).orElse(null);
                if (item == null || item == Items.AIR) {
                    return;
                }
            }
            GPJizhiStaffItem.setMarkedItem(staff, item);
            player.containerMenu.broadcastChanges();
        });
    }
}
