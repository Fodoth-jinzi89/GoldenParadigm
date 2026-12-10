package net.fodoth.skina.goldenparadigm.network.packet;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortField;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 把端口窗口里编辑过的文本框内容送到方块实体。
 *
 * <p>在输入框失去焦点时发送，而不是每次按键都发：值只需在玩家打完字后到达服务端，每个字符一个包
 * 纯属浪费流量。</p>
 *
 * <p>服务端会重新校验一切。文本框自己的长度限制是给玩家的便利，不是保证——改过的客户端能发任意字符串。</p>
 */
public record C2SPortTextPacket(BlockPos pos, GPPortField field, String value)
        implements CustomPacketPayload {

    public static final Type<C2SPortTextPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "port_text"));

    /**
     * 手写：字段是枚举、文本有长度上限，两者都不能在不加类型转换的情况下干净地映射到组合编解码器，
     * 而类型转换会掩盖真正的类型错误。
     */
    public static final StreamCodec<FriendlyByteBuf, C2SPortTextPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public C2SPortTextPacket decode(FriendlyByteBuf buffer) {
                    BlockPos pos = buffer.readBlockPos();
                    GPPortField field =
                            buffer.readEnum(GPPortField.class);
                    String value = buffer.readUtf(AbstractGPPortBE.TEXT_LIMIT);
                    return new C2SPortTextPacket(pos, field, value);
                }

                @Override
                public void encode(FriendlyByteBuf buffer, C2SPortTextPacket packet) {
                    buffer.writeBlockPos(packet.pos());
                    buffer.writeEnum(packet.field());
                    buffer.writeUtf(packet.value(), AbstractGPPortBE.TEXT_LIMIT);
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SPortTextPacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            // 与其他方块交互一样做距离检查：数据包改不了玩家根本打不开的端口。
            if (!player.level().isLoaded(pkt.pos())) {
                return;
            }
            if (player.distanceToSqr(
                    pkt.pos().getX() + 0.5D, pkt.pos().getY() + 0.5D, pkt.pos().getZ() + 0.5D) > 64.0D) {
                return;
            }
            if (player.level().getBlockEntity(pkt.pos()) instanceof AbstractGPPortBE port) {
                port.setText(pkt.field(), pkt.value());
            }
        });
    }
}
