package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SyncWrenchChannelPacket(BlockPos pos, int channel) implements CustomPacketPayload {
    public static final Type<SyncWrenchChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wrench_channel"));

    public static final StreamCodec<FriendlyByteBuf, SyncWrenchChannelPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWrenchChannelPacket::write, SyncWrenchChannelPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(channel);
    }

    public static SyncWrenchChannelPacket decode(FriendlyByteBuf buf) {
        return new SyncWrenchChannelPacket(buf.readBlockPos(), buf.readInt());
    }

    public static void handle(SyncWrenchChannelPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                ItemStack stack = player.getMainHandItem();
                if (FactoryWrenchItem.isFactoryWrench(stack)) {
                    FactoryWrenchItem.setChannel(stack, msg.channel());
                }
            }
        });
    }
}
