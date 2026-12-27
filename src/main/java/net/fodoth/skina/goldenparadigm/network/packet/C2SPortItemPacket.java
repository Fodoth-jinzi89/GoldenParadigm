package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 端口窗口里对物品堆叠的一次点击：左/右键拾取或放置、空网格放置、shift 转移。
 */
public record C2SPortItemPacket(BlockPos pos, int slot, int button, boolean quick)
        implements CustomPacketPayload {

    public static final Type<C2SPortItemPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "port_item"));

    public static final StreamCodec<FriendlyByteBuf, C2SPortItemPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public C2SPortItemPacket decode(FriendlyByteBuf buffer) {
                    return new C2SPortItemPacket(buffer.readBlockPos(),
                            buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
                }

                @Override
                public void encode(FriendlyByteBuf buffer, C2SPortItemPacket packet) {
                    buffer.writeBlockPos(packet.pos());
                    buffer.writeVarInt(packet.slot());
                    buffer.writeVarInt(packet.button());
                    buffer.writeBoolean(packet.quick());
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SPortItemPacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.level().isLoaded(pkt.pos())) {
                return;
            }
            if (player.distanceToSqr(
                    pkt.pos().getX() + 0.5D, pkt.pos().getY() + 0.5D,
                    pkt.pos().getZ() + 0.5D) > 64.0D) {
                return;
            }
            if (!(player.level().getBlockEntity(pkt.pos()) instanceof AbstractGPPortBE port)) {
                return;
            }
            if (!(player.containerMenu instanceof AbstractGPPortMenu menu)
                    || menu.port() != port) {
                return;
            }
            menu.clickPortItem(player, pkt.slot(), pkt.button(), pkt.quick());
        });
    }
}
