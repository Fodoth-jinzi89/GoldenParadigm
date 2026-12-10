package net.fodoth.skina.goldenparadigm.network.packet;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeProductLine;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeProduct;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 机器当前正在运行的反应的产物。
 *
 * <p>GUI 需要的一切都在服务端解析完毕、以纯数据发来：每项输出及其单次产量，再加上一次合成耗时多少
 * tick。屏幕因此从不接触任何配方类——它只画交给它的东西，于是另一台有自己配方类型的机器也能复用
 * 同一份列表。</p>
 *
 * <p>空列表表示“没有在跑”，这正是让 GUI 不去列出产出速率的原因。</p>
 */
public record S2CReactionProductsPacket(BlockPos pos, List<GPRecipeStack> outputs, int processingTime)
        implements CustomPacketPayload {

    public static final Type<S2CReactionProductsPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "reaction_products"));

    public static final StreamCodec<FriendlyByteBuf, S2CReactionProductsPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull S2CReactionProductsPacket decode(FriendlyByteBuf buffer) {
                    BlockPos pos = buffer.readBlockPos();
                    int processingTime = buffer.readVarInt();
                    List<GPRecipeStack> outputs = buffer.readList(GPRecipeStack.STREAM_CODEC);
                    return new S2CReactionProductsPacket(pos, outputs, processingTime);
                }

                @Override
                public void encode(FriendlyByteBuf buffer, S2CReactionProductsPacket packet) {
                    buffer.writeBlockPos(packet.pos());
                    buffer.writeVarInt(packet.processingTime());
                    buffer.writeCollection(packet.outputs(), GPRecipeStack.STREAM_CODEC);
                }
            };

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(S2CReactionProductsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (packet.outputs().isEmpty()) {
                GPRecipeProduct.put(packet.pos().asLong(), List.of());
                return;
            }
            List<GPRecipeProductLine> lines = new ArrayList<>(packet.outputs().size());
            for (GPRecipeStack output : packet.outputs()) {
                lines.add(new GPRecipeProductLine(
                        output, output.amount(), packet.processingTime()));
            }
            GPRecipeProduct.put(packet.pos().asLong(), lines);
        });
    }
}
