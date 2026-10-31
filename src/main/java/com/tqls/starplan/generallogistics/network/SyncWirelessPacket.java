package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncWirelessPacket(CompoundTag data) implements CustomPacketPayload {
    public static final Type<SyncWirelessPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wireless"));

    public static final StreamCodec<FriendlyByteBuf, SyncWirelessPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWirelessPacket::write, SyncWirelessPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(data);
    }

    public static SyncWirelessPacket decode(FriendlyByteBuf buf) {
        return new SyncWirelessPacket(buf.readNbt());
    }

    public static void handle(SyncWirelessPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            // 问题11（P-11a / RC-16）：应用无线存储数据到客户端快照（全量替换）。
            // 数据层（服务端广播链 BlockEvents.broadcastWireless/sendWirelessTo）早已齐备，
            // 此前 handle 空 TODO = 呈现层数据源断供；消费方 ClientWirelessRegistry（P-11b BER）。
            com.tqls.starplan.generallogistics.client.ClientWirelessRegistry.clientApply(msg.data());
        });
    }
}
