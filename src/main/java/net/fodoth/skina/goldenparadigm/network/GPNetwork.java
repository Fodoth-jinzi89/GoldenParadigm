package net.fodoth.skina.goldenparadigm.network;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineNamePacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineOverclockPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineParallelPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineStructureTierPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortItemPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortTextPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortTogglePacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SOpenJizhiStaffPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetProjectorDataPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetToolMarkPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SSetToolModePacket;
import net.fodoth.skina.goldenparadigm.network.packet.S2CHighlightBlockPacket;
import net.fodoth.skina.goldenparadigm.network.packet.S2CReactionProductsPacket;
import net.fodoth.skina.goldenparadigm.network.packet.S2CRecipeLockPacket;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 网络包注册。 */
@EventBusSubscriber(modid = GoldenParadigm.MODID)
public final class GPNetwork {

    private GPNetwork() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToServer(C2SPortTextPacket.TYPE, C2SPortTextPacket.STREAM_CODEC,
                C2SPortTextPacket::handle);
        registrar.playToServer(C2SPortTogglePacket.TYPE, C2SPortTogglePacket.STREAM_CODEC,
                C2SPortTogglePacket::handle);
        registrar.playToServer(C2SPortItemPacket.TYPE, C2SPortItemPacket.STREAM_CODEC,
                C2SPortItemPacket::handle);
        registrar.playToServer(C2SMachineNamePacket.TYPE, C2SMachineNamePacket.STREAM_CODEC,
                C2SMachineNamePacket::handle);
        registrar.playToServer(C2SMachineOverclockPacket.TYPE, C2SMachineOverclockPacket.STREAM_CODEC,
                C2SMachineOverclockPacket::handle);
        registrar.playToServer(C2SMachineParallelPacket.TYPE, C2SMachineParallelPacket.STREAM_CODEC,
                C2SMachineParallelPacket::handle);
        registrar.playToServer(C2SMachineStructureTierPacket.TYPE,
                C2SMachineStructureTierPacket.STREAM_CODEC, C2SMachineStructureTierPacket::handle);
        registrar.playToServer(C2SSetToolMarkPacket.TYPE, C2SSetToolMarkPacket.STREAM_CODEC,
                C2SSetToolMarkPacket::handle);
        registrar.playToServer(C2SSetToolModePacket.TYPE, C2SSetToolModePacket.STREAM_CODEC,
                C2SSetToolModePacket::handle);
        registrar.playToServer(C2SSetProjectorDataPacket.TYPE,
                C2SSetProjectorDataPacket.STREAM_CODEC, C2SSetProjectorDataPacket::handle);
        registrar.playToServer(C2SOpenJizhiStaffPacket.TYPE, C2SOpenJizhiStaffPacket.STREAM_CODEC,
                C2SOpenJizhiStaffPacket::handle);

        registrar.playToClient(S2CReactionProductsPacket.TYPE, S2CReactionProductsPacket.STREAM_CODEC,
                S2CReactionProductsPacket::handle);
        registrar.playToClient(S2CRecipeLockPacket.TYPE, S2CRecipeLockPacket.STREAM_CODEC,
                S2CRecipeLockPacket::handle);
        registrar.playToClient(S2CHighlightBlockPacket.TYPE, S2CHighlightBlockPacket.STREAM_CODEC,
                S2CHighlightBlockPacket::handle);
    }
}
