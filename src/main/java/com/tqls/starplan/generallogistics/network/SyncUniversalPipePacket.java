package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.tileentity.UniversalPipeTileEntity;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;

/**
 * 通用管道过滤同步（C→S，旧方向散键 schema，已弃用）。
 *
 * <p>步骤 1.7d 裁决（方案 §8 开放项 4 的"复用"选项）：通用管道整包配置统一走
 * {@link SyncFilterPacket}（{@code Filters.0/1/2} 三套齐备，服务端覆写
 * {@code applyConfig} 分发），本包不再有 GUI 构造点。保留类型/编解码与注册仅为通道兼容；
 * handler 按步骤 1.8 三重校验（距离 ≤8 格 + GUI 归属 + 目标 BE 类型）走完全套守卫后
 * 恒拒收并记日志——即使被伪造也无任何写入面。</p>
 */
public record SyncUniversalPipePacket(BlockPos pos, Map<Direction, Integer> filters) implements CustomPacketPayload {
    public static final Type<SyncUniversalPipePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_universal_pipe"));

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
            // 步骤 1.8 三重校验（与 SyncFilterPacket 同模板），随后恒拒收（旧 schema 已弃用）。
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            BlockPos pos = msg.pos();
            if (pos == null || msg.filters() == null) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                ModLog.LOGGER.debug("[GL] dropped SyncUniversalPipePacket from {} — too far from {}",
                        player.getName().getString(), pos);
                return;
            }
            if (!(player.containerMenu instanceof UniversalPipeMenu menu) || !menu.getPos().equals(pos)) {
                ModLog.LOGGER.debug("[GL] dropped SyncUniversalPipePacket from {} — GUI ownership mismatch",
                        player.getName().getString());
                return;
            }
            BlockEntity be = player.level().getBlockEntity(pos);
            if (!(be instanceof UniversalPipeTileEntity)) {
                ModLog.LOGGER.debug("[GL] dropped SyncUniversalPipePacket from {} — target not a universal pipe",
                        player.getName().getString());
                return;
            }
            // 校验通过也拒收：旧方向散键 schema 与统一 schema 不兼容，合法 GUI 一律走
            // SyncFilterPacket（步骤 1.7d 裁决）。
            ModLog.LOGGER.debug("[GL] rejected SyncUniversalPipePacket from {} — deprecated schema, use SyncFilterPacket",
                    player.getName().getString());
        });
    }
}
