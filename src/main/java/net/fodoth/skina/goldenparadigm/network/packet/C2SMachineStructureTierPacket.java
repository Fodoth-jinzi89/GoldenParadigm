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
 * 告诉服务端玩家想让这个主机建哪个等级的形状。
 *
 * <p>等级在客户端选定，因为手上的投影器数量只有那边知道；但只有服务端能据此行事：形状必须在那边
 * 匹配并建造。每次选择发一条消息，两边就不必各自用一套规则推出同一个数字。</p>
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
            // 与其他机器消息相同的触达检查：客户端不能去改一台它隔了老远的主机。
            if (player.distanceToSqr(
                    packet.pos().getX() + 0.5D, packet.pos().getY() + 0.5D, packet.pos().getZ() + 0.5D) > 64.0D) {
                return;
            }
            if (!(player.level().getBlockEntity(packet.pos()) instanceof GPBasicChemicalReactorBE machine)) {
                return;
            }
            if (!GPBasicChemicalReactorBE.hasTier(packet.tier())) {
                return;
            }
            // 已成型的主机会拒绝这次更改；那就明说，而不是默默无视滚轮。
            if (!machine.setStructureTier(packet.tier())) {
                if (machine.isFormed()) {
                    player.displayClientMessage(
                            Component.translatable("message.goldenparadigm.chemical_reactor.tier_formed"), true);
                }
            }
        });
    }
}
