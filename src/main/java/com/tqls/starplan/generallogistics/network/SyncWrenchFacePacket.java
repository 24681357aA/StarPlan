package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 无线管理器扳手接口面同步（C→S，<b>死注册包</b>）。
 *
 * <p>H1 收口（t11 复核 {@code build/gl-audit/exec-review.md}）：全仓无任何合法发送方（仅
 * {@link ModNetwork} 注册保通道兼容），旧 handler 零校验直调
 * {@code manager.setFace(1, …)}（channel 硬编码 1，方案 X6 点名未排修复步），构成
 * "任意距离改写任意无线管理器 1 号频道接口面"的远程改写面。handler 现恒拒收：
 * 不读内容、不写任何状态；保留类型/编解码与注册仅为通道 ID 兼容。
 * 合法路径走服务端 {@code BlockEvents.setFactoryWrenchFace}（工厂扳手本地登记）。</p>
 */
public record SyncWrenchFacePacket(BlockPos pos, Direction face, boolean blocked) implements CustomPacketPayload {
    public static final Type<SyncWrenchFacePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wrench_face"));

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
            // H1：死注册包，仅保通道兼容，无写入面——恒拒收，不解析业务内容、不写任何状态。
            if (ctx.player() instanceof ServerPlayer player) {
                ModLog.LOGGER.warn("[GL] rejected SyncWrenchFacePacket from {} at {} — dead-registered packet, no write face",
                        player.getName().getString(), msg.pos());
            }
        });
    }
}
