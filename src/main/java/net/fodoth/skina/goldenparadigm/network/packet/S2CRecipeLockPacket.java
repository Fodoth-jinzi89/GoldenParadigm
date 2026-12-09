package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeLocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 告诉客户端机器锁定了哪条配方，或锁定已解除。
 *
 * <p>只在状态切换时发送——锁定与解锁——因为锁生效期间 id 不会变。tooltip 从 {@link GPRecipeLocks}
 * 读取，所以屏幕在客户端从不接触方块实体。</p>
 */
public record S2CRecipeLockPacket(BlockPos pos, @Nullable ResourceLocation recipe)
        implements CustomPacketPayload {

    public static final Type<S2CRecipeLockPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "recipe_lock"));

    public static final StreamCodec<FriendlyByteBuf, S2CRecipeLockPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull S2CRecipeLockPacket decode(FriendlyByteBuf buffer) {
                    BlockPos pos = buffer.readBlockPos();
                    // 前置一个标志位，让“没有锁定”显式表达，而不是靠一个哨兵 id。
                    ResourceLocation recipe = buffer.readBoolean()
                            ? buffer.readResourceLocation()
                            : null;
                    return new S2CRecipeLockPacket(pos, recipe);
                }

                @Override
                public void encode(FriendlyByteBuf buffer, S2CRecipeLockPacket packet) {
                    buffer.writeBlockPos(packet.pos());
                    buffer.writeBoolean(packet.recipe() != null);
                    if (packet.recipe() != null) {
                        buffer.writeResourceLocation(packet.recipe());
                    }
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(S2CRecipeLockPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (packet.recipe() == null) {
                GPRecipeLocks.remove(packet.pos().asLong());
            } else {
                GPRecipeLocks.put(packet.pos().asLong(), packet.recipe());
            }
        });
    }
}
