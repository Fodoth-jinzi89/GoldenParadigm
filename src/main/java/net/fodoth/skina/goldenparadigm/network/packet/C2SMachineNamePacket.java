package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.machine.be.GPBasicChemicalReactorBE;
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
 * 从机器自己的窗口给它改名。
 *
 * <p>与端口文本包分开，因为两者作用于不同的方块实体，且只有这里能携带带样式的名称：机器名是一整个
 * component，它的 tooltip 会显示那种样式，在这里压平成纯文本就会丢掉。</p>
 */
public record C2SMachineNamePacket(BlockPos pos, String name) implements CustomPacketPayload {

    /** 允许的最长名称，与原版铁砧自身的上限一致。 */
    public static final int NAME_LIMIT = 50;

    public static final Type<C2SMachineNamePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "machine_name"));

    public static final StreamCodec<FriendlyByteBuf, C2SMachineNamePacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeBlockPos(packet.pos());
                        buffer.writeUtf(packet.name(), NAME_LIMIT);
                    },
                    buffer -> new C2SMachineNamePacket(buffer.readBlockPos(),
                            buffer.readUtf(NAME_LIMIT)));

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SMachineNamePacket pkt, IPayloadContext ctx) {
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
            if (player.level().getBlockEntity(pkt.pos())
                    instanceof GPBasicChemicalReactorBE machine) {
                // 空名称会清掉覆盖名，这也正是清空输入框应当做的事。
                machine.setCustomName(pkt.name().isBlank()
                        ? null : Component.literal(pkt.name()));
            }
        });
    }
}
