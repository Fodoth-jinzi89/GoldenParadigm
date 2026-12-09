package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.port.be.GPPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 拨动端口两个开关中的一个。
 *
 * <p>结果由方块实体决定，而不是客户端：这里只携带请求，由服务端施加到该位置的端口上。距离与存在性
 * 按任何方块交互的同一方式检查，所以数据包到不了玩家根本打不开的端口。</p>
 */
public record C2SPortTogglePacket(BlockPos pos, Target target) implements CustomPacketPayload {

    /** 要拨动哪个开关。 */
    public enum Target {
        /** 该端口是否参与机器。 */
        ENABLED,
        /** 每个条目占一格，还是按需跨越多格。 */
        STACK_MODE,
        /** 该端口是否也贯通自己这一面。 */
        ACTIVE,
        /**
         * 总成在其通道里是否算作一个能量仓。
         *
         * <p>总成不是某一种仓，所以由它自行决定：加入意味着参与同级仓的盘点，此时孤立的总成会像
         * 孤立的仓一样以半速供电。被隔离的总成仍是机器可以输入输出的零件，只是不贡献电力——
         * 对于一条已经有仓的线路来说，这正合心意。</p>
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
