package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.port.GPPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * Flips one of a port's two switches.
 *
 * <p>The block entity decides the outcome, not the client: this only carries the request, and the
 * server applies it to the port at that position. Range and existence are checked the same way as
 * any other block interaction, so a packet cannot reach a port the player could not have opened.</p>
 */
public record C2SPortTogglePacket(BlockPos pos, Target target) implements CustomPacketPayload {

    /** Which switch to flip. */
    public enum Target {
        /** Whether the port takes part in the machine. */
        ENABLED,
        /** Whether each entry occupies one cell or spans as many as it needs. */
        STACK_MODE,
        /** Whether the port also reaches through its own face. */
        ACTIVE,
        /**
         * Whether an assembly counts as an energy hatch in its channel.
         *
         * <p>The assembly is not a hatch of one kind, so it decides this for itself: joining means
         * it takes part in the same-tier census, and a lone assembly then supplies at half rate the
         * way a lone hatch does. An isolated one is still a part the machine can feed and drain, it
         * just contributes no power — which is what a line that already has a hatch wants.</p>
         */
        ENERGY_CHANNEL
    }

    public static final Type<C2SPortTogglePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "port_toggle"));

    public static final StreamCodec<FriendlyByteBuf, C2SPortTogglePacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeBlockPos(packet.pos());
                        buffer.writeEnum(packet.target());
                    },
                    buffer -> new C2SPortTogglePacket(buffer.readBlockPos(),
                            buffer.readEnum(Target.class)));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SPortTogglePacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.level().isLoaded(pkt.pos())) {
                return;
            }
            if (player.distanceToSqr(
                    pkt.pos().getX() + 0.5D, pkt.pos().getY() + 0.5D, pkt.pos().getZ() + 0.5D) > 64.0D) {
                return;
            }
            if (player.level().getBlockEntity(pkt.pos()) instanceof GPPortBlockEntity port) {
                switch (pkt.target()) {
                    case ENABLED -> port.setEnabled(!port.isEnabled());
                    case STACK_MODE -> port.toggleSingleCell();
                    case ACTIVE -> port.toggleActive();
                    case ENERGY_CHANNEL -> port.toggleJoinsEnergyChannel();
                }
            }
        });
    }
}
