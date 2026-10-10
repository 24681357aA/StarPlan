package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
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

public record SyncFilterPacket(BlockPos pos, CompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncFilterPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "sync_filter"));

    public static final StreamCodec<FriendlyByteBuf, SyncFilterPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncFilterPacket::write, SyncFilterPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNbt(config);
    }

    public static SyncFilterPacket decode(FriendlyByteBuf buf) {
        return new SyncFilterPacket(buf.readBlockPos(), buf.readNbt());
    }

    public static void handle(SyncFilterPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                BlockEntity be = level.getBlockEntity(msg.pos());
                if (be instanceof PipeTileEntity pipe) {
                    pipe.applyConfig(msg.config());
                }
            }
        });
    }
}
