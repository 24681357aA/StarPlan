package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.generallogistics.blocks.tileentity.UniversalPipeTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

import java.util.EnumMap;
import java.util.Map;

public record SyncUniversalPipePacket(BlockPos pos, Map<Direction, Integer> filters) implements CustomPacketPayload {
    public static final Type<SyncUniversalPipePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "sync_universal_pipe"));

    public static final StreamCodec<FriendlyByteBuf, SyncUniversalPipePacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncUniversalPipePacket::write, SyncUniversalPipePacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(filters.size());
        for (var entry : filters.entrySet()) {
            buf.writeEnum(entry.getKey());
            buf.writeInt(entry.getValue());
        }
    }

    public static SyncUniversalPipePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int size = buf.readInt();
        Map<Direction, Integer> map = new EnumMap<>(Direction.class);
        for (int i = 0; i < size; i++) {
            map.put(buf.readEnum(Direction.class), buf.readInt());
        }
        return new SyncUniversalPipePacket(pos, map);
    }

    public static void handle(SyncUniversalPipePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                BlockEntity be = level.getBlockEntity(msg.pos());
                if (be instanceof UniversalPipeTileEntity universal) {
                    CompoundTag config = new CompoundTag();
                    for (var entry : msg.filters().entrySet()) {
                        config.putInt(entry.getKey().getName(), entry.getValue());
                    }
                    universal.applyConfig(config);
                }
            }
        });
    }
}
