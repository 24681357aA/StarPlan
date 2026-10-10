package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncManagerChannelPacket(BlockPos pos, int channel, CompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncManagerChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "sync_manager_channel"));

    public static final StreamCodec<FriendlyByteBuf, SyncManagerChannelPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncManagerChannelPacket::write, SyncManagerChannelPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(channel);
        buf.writeNbt(config);
    }

    public static SyncManagerChannelPacket decode(FriendlyByteBuf buf) {
        return new SyncManagerChannelPacket(buf.readBlockPos(), buf.readInt(), buf.readNbt());
    }

    public static void handle(SyncManagerChannelPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                BlockEntity be = level.getBlockEntity(msg.pos());
                if (be instanceof WirelessManagerTileEntity manager) {
                    manager.ensureChannel(msg.channel());
                    manager.setChanged();
                }
            }
        });
    }
}
