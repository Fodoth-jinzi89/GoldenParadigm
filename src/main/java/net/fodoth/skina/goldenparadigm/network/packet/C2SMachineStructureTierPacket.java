package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.machine.GPMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Tells the server which tier shape the player is asking this host to build.
 *
 * <p>The tier is chosen on the client, because that is where the projector count in hand is known,
 * but only the server may act on it: the shape has to be matched and built there. One message per
 * choice keeps the two sides from deriving the same number through separate rules.</p>
 */
public record C2SMachineStructureTierPacket(BlockPos pos, int tier) implements CustomPacketPayload {

    public static final Type<C2SMachineStructureTierPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "machine_structure_tier"));

    public static final StreamCodec<FriendlyByteBuf, C2SMachineStructureTierPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeBlockPos(packet.pos());
                        buffer.writeVarInt(packet.tier());
                    },
                    buffer -> new C2SMachineStructureTierPacket(buffer.readBlockPos(), buffer.readVarInt()));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SMachineStructureTierPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.level().isLoaded(packet.pos())) {
                return;
            }
            // Same reach check the other machine messages use: a client may not repoint a host it
            // is nowhere near.
            if (player.distanceToSqr(
                    packet.pos().getX() + 0.5D, packet.pos().getY() + 0.5D, packet.pos().getZ() + 0.5D) > 64.0D) {
                return;
            }
            if (!(player.level().getBlockEntity(packet.pos()) instanceof GPMachineBlockEntity machine)) {
                return;
            }
            if (!GPMachineBlockEntity.hasTier(packet.tier())) {
                return;
            }
            // A formed machine refuses the change; say so rather than silently ignoring the wheel.
            if (!machine.setStructureTier(packet.tier())) {
                if (machine.isFormed()) {
                    player.displayClientMessage(
                            Component.translatable("message.goldenparadigm.chemical_reactor.tier_formed"), true);
                }
            }
        });
    }
}
