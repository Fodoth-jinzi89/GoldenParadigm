package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.host.GPClientHighlightHook;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** 服务端要求客户端高亮某个方块并把视角转向它。 */
public record S2CHighlightBlockPacket(BlockPos pos, ResourceLocation dimension)
        implements CustomPacketPayload {

    public static final Type<S2CHighlightBlockPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "highlight_block"));

    public static final StreamCodec<FriendlyByteBuf, S2CHighlightBlockPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeBlockPos(packet.pos());
                        buffer.writeResourceLocation(packet.dimension());
                    },
                    buffer -> new S2CHighlightBlockPacket(
                            buffer.readBlockPos(), buffer.readResourceLocation()));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(S2CHighlightBlockPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> GPClientHighlightHook.highlight(
                packet.pos(), packet.dimension()));
    }
}
