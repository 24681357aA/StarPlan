package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.logic.RouterGhostStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncGhostPacket(CompoundTag data) implements CustomPacketPayload {
    public static final Type<SyncGhostPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_ghost"));

    public static final StreamCodec<FriendlyByteBuf, SyncGhostPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncGhostPacket::write, SyncGhostPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(data);
    }

    public static SyncGhostPacket decode(FriendlyByteBuf buf) {
        return new SyncGhostPacket(buf.readNbt());
    }

    public static void handle(SyncGhostPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            RouterGhostStorage.clientApply(msg.data());
        });
    }
}
