package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncWirelessChannelPacket(int channel) implements CustomPacketPayload {
    public static final Type<SyncWirelessChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wireless_channel"));

    public static final StreamCodec<FriendlyByteBuf, SyncWirelessChannelPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWirelessChannelPacket::write, SyncWirelessChannelPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeInt(channel);
    }

    public static SyncWirelessChannelPacket decode(FriendlyByteBuf buf) {
        return new SyncWirelessChannelPacket(buf.readInt());
    }

    public static void handle(SyncWirelessChannelPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            // TODO: 应用无线频道配置
        });
    }
}
