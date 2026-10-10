package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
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

public record SyncRouterPacket(BlockPos pos, CompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncRouterPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "sync_router"));

    public static final StreamCodec<FriendlyByteBuf, SyncRouterPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncRouterPacket::write, SyncRouterPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNbt(config);
    }

    public static SyncRouterPacket decode(FriendlyByteBuf buf) {
        return new SyncRouterPacket(buf.readBlockPos(), buf.readNbt());
    }

    public static void handle(SyncRouterPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                Level level = player.level();
                BlockEntity be = level.getBlockEntity(msg.pos());
                if (be instanceof RouterTileEntity router) {
                    router.applyConfig(msg.config());
                }
            }
        });
    }
}
