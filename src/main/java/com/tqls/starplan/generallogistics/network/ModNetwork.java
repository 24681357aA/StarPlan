package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = StarPlan.MODID)
public final class ModNetwork {
    public static final ResourceLocation CHANNEL_ID =
        ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "main");

    private ModNetwork() {}

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(CHANNEL_ID.toString());

        // C→S packets (客户端发送到服务端)
        registrar.playToServer(
            SyncFilterPacket.TYPE,
            SyncFilterPacket.STREAM_CODEC,
            SyncFilterPacket::handle);

        registrar.playToServer(
            SyncRouterPacket.TYPE,
            SyncRouterPacket.STREAM_CODEC,
            SyncRouterPacket::handle);

        registrar.playToServer(
            SyncUniversalPipePacket.TYPE,
            SyncUniversalPipePacket.STREAM_CODEC,
            SyncUniversalPipePacket::handle);

        registrar.playToServer(
            SyncWirelessChannelPacket.TYPE,
            SyncWirelessChannelPacket.STREAM_CODEC,
            SyncWirelessChannelPacket::handle);

        registrar.playToServer(
            SyncWrenchChannelPacket.TYPE,
            SyncWrenchChannelPacket.STREAM_CODEC,
            SyncWrenchChannelPacket::handle);

        registrar.playToServer(
            SyncWrenchFacePacket.TYPE,
            SyncWrenchFacePacket.STREAM_CODEC,
            SyncWrenchFacePacket::handle);

        registrar.playToServer(
            SyncManagerChannelPacket.TYPE,
            SyncManagerChannelPacket.STREAM_CODEC,
            SyncManagerChannelPacket::handle);

        registrar.playToServer(
            SyncWrenchBatchFacePacket.TYPE,
            SyncWrenchBatchFacePacket.STREAM_CODEC,
            SyncWrenchBatchFacePacket::handle);

        // S→C packets (服务端发送到客户端)
        registrar.playToClient(
            SyncGhostPacket.TYPE,
            SyncGhostPacket.STREAM_CODEC,
            SyncGhostPacket::handle);

        registrar.playToClient(
            SyncWirelessPacket.TYPE,
            SyncWirelessPacket.STREAM_CODEC,
            SyncWirelessPacket::handle);
    }
}
