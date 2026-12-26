package net.fodoth.skina.goldenparadigm.network.packet;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.impl.common.projector.GPProjectorItem;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 客户端把结构页拷贝的等级与方块替换状态写入手持投影仪。 */
public record C2SSetProjectorDataPacket(ResourceLocation structure, int tier, String titleKey,
                                        List<Edit> edits) implements CustomPacketPayload {

    public record Edit(BlockPos pos, ResourceLocation block) {
    }

    public static final Type<C2SSetProjectorDataPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    GoldenParadigm.MODID, "set_projector_data"));

    public static final StreamCodec<FriendlyByteBuf, C2SSetProjectorDataPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, packet) -> {
                        buffer.writeResourceLocation(packet.structure());
                        buffer.writeVarInt(packet.tier());
                        buffer.writeUtf(packet.titleKey());
                        buffer.writeVarInt(packet.edits().size());
                        for (Edit edit : packet.edits()) {
                            buffer.writeBlockPos(edit.pos());
                            buffer.writeResourceLocation(edit.block());
                        }
                    },
                    buffer -> {
                        ResourceLocation structure = buffer.readResourceLocation();
                        int tier = buffer.readVarInt();
                        String titleKey = buffer.readUtf();
                        int size = buffer.readVarInt();
                        List<Edit> edits = new ArrayList<>(size);
                        for (int index = 0; index < size; index++) {
                            edits.add(new Edit(buffer.readBlockPos(),
                                    buffer.readResourceLocation()));
                        }
                        return new C2SSetProjectorDataPacket(structure, tier, titleKey,
                                List.copyOf(edits));
                    });

    public static C2SSetProjectorDataPacket of(GPProjectorItem.CopiedStructure copied) {
        List<Edit> edits = new ArrayList<>(copied.edits().size());
        for (Map.Entry<BlockPos, Block> entry : copied.edits().entrySet()) {
            edits.add(new Edit(entry.getKey(),
                    BuiltInRegistries.BLOCK.getKey(entry.getValue())));
        }
        return new C2SSetProjectorDataPacket(copied.structure(), copied.tier(),
                copied.titleKey(), List.copyOf(edits));
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(C2SSetProjectorDataPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ItemStack held = player.getMainHandItem();
            if (!held.is(GPItems.PROJECTOR.get())) {
                return;
            }
            Map<BlockPos, Block> edits = new LinkedHashMap<>();
            for (Edit edit : packet.edits()) {
                BuiltInRegistries.BLOCK.getOptional(edit.block())
                        .ifPresent(block -> edits.put(edit.pos(), block));
            }
            GPProjectorItem.setCopiedStructure(held,
                    new GPProjectorItem.CopiedStructure(packet.structure(), packet.tier(),
                            packet.titleKey(), edits));
            player.containerMenu.broadcastChanges();
        });
    }
}
