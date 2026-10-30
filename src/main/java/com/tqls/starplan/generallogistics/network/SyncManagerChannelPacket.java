package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 无线管理器频道灌入（C→S，<b>死注册包</b>）。
 *
 * <p>H2 收口（t11 复核 {@code build/gl-audit/exec-review.md}）：全仓无任何合法发送方，
 * 旧 handler 零校验直调 {@code manager.ensureChannel(msg.channel())}——恶意客户端可向
 * 任意管理器灌 1..N 频道（耗内存/污染配置）。handler 现恒拒收：不读内容、不写任何状态；
 * 保留类型/编解码与注册仅为通道 ID 兼容。合法频道管理走服务端
 * {@code BlockEvents.setFactoryWrenchFace} / {@code WirelessManagerBlock.openChannelGui}。</p>
 */
public record SyncManagerChannelPacket(BlockPos pos, int channel, CompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncManagerChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_manager_channel"));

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
            // H2：死注册包，仅保通道兼容，无写入面——恒拒收，不解析业务内容、不写任何状态。
            if (ctx.player() instanceof ServerPlayer player) {
                ModLog.LOGGER.warn("[GL] rejected SyncManagerChannelPacket from {} at {} — dead-registered packet, no write face",
                        player.getName().getString(), msg.pos());
            }
        });
    }
}
