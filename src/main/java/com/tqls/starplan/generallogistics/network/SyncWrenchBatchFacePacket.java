package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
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

import java.util.ArrayList;
import java.util.List;

public record SyncWrenchBatchFacePacket(List<BlockPos> positions, Direction face, boolean blocked) implements CustomPacketPayload {
    public static final Type<SyncWrenchBatchFacePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wrench_batch_face"));

    public static final StreamCodec<FriendlyByteBuf, SyncWrenchBatchFacePacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWrenchBatchFacePacket::write, SyncWrenchBatchFacePacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeInt(positions.size());
        for (BlockPos p : positions) buf.writeBlockPos(p);
        buf.writeEnum(face);
        buf.writeBoolean(blocked);
    }

    public static SyncWrenchBatchFacePacket decode(FriendlyByteBuf buf) {
        int size = buf.readInt();
        List<BlockPos> positions = new ArrayList<>(size);
        for (int i = 0; i < size; i++) positions.add(buf.readBlockPos());
        return new SyncWrenchBatchFacePacket(positions, buf.readEnum(Direction.class), buf.readBoolean());
    }

    public static void handle(SyncWrenchBatchFacePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                // TODO: 批量设置接口面
            }
        });
    }
}
