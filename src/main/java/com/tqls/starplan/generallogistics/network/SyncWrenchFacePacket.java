package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncWrenchFacePacket(BlockPos pos, Direction face, boolean blocked) implements CustomPacketPayload {
    public static final Type<SyncWrenchFacePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "sync_wrench_face"));

    public static final StreamCodec<FriendlyByteBuf, SyncWrenchFacePacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWrenchFacePacket::write, SyncWrenchFacePacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(face);
        buf.writeBoolean(blocked);
    }

    public static SyncWrenchFacePacket decode(FriendlyByteBuf buf) {
        return new SyncWrenchFacePacket(buf.readBlockPos(), buf.readEnum(Direction.class), buf.readBoolean());
    }

    public static void handle(SyncWrenchFacePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                BlockEntity be = level.getBlockEntity(msg.pos());
                if (be instanceof WirelessManagerTileEntity manager) {
                    manager.setFace(1, msg.pos(), msg.face(), msg.blocked());
                }
            }
        });
    }
}
