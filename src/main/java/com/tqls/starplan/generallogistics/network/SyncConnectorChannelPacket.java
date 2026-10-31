package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;
import com.tqls.starplan.generallogistics.events.BlockEvents;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 问题8（P-8 / RC-11）：无线连接器频道关窗回传（C2S）。
 *
 * <p>时序硬约束：客户端在 {@code WirelessConnectorScreen.onClose()} 的 {@code super}
 * 之前发送——vanilla {@code super.onClose()} 内部先发 ServerboundContainerClosePacket，
 * 之后服务端 GUI 归属校验（containerMenu 已重置）会拒收任何后续回传包。</p>
 *
 * <p>服务端语义：channel {@code trim()} 归一化；<b>空串 = 断开</b>（te.setChannel("") +
 * storage.remove，避免空串作为频道名登记进 SavedData——实读 RouterWirelessStorage.setChannel:105-123
 * 会把空串 put 进 connectorChannels 成为空键条目）；非空 = setChannel + storage.setChannel；
 * 末尾 broadcastWireless 全服广播（联动 P-11a 客户端刷新点③）。</p>
 */
public record SyncConnectorChannelPacket(BlockPos pos, String channel) implements CustomPacketPayload {
    public static final Type<SyncConnectorChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_connector_channel"));

    public static final StreamCodec<FriendlyByteBuf, SyncConnectorChannelPacket> STREAM_CODEC =
            StreamCodec.ofMember(SyncConnectorChannelPacket::write, SyncConnectorChannelPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(channel, 64);
    }

    public static SyncConnectorChannelPacket decode(FriendlyByteBuf buf) {
        return new SyncConnectorChannelPacket(buf.readBlockPos(), buf.readUtf(64));
    }

    public static void handle(SyncConnectorChannelPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            // 五道守卫（同 SyncRouterPacket 模板）：玩家/距离/GUI 归属/目标类型/参数。
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            BlockPos pos = msg.pos();
            String channel = msg.channel() == null ? "" : msg.channel().trim();
            if (pos == null) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                ModLog.LOGGER.debug("[GL] dropped SyncConnectorChannelPacket from {} — too far from {}",
                        player.getName().getString(), pos);
                return;
            }
            // GUI 归属：只接受玩家当前打开的 WirelessConnectorMenu 指向的连接器。
            if (!(player.containerMenu instanceof WirelessConnectorMenu menu) || !menu.getPos().equals(pos)) {
                ModLog.LOGGER.debug("[GL] dropped SyncConnectorChannelPacket from {} — no matching open GUI",
                        player.getName().getString());
                return;
            }
            if (!(player.level() instanceof ServerLevel serverLevel)) {
                return;
            }
            if (!(serverLevel.getBlockEntity(pos) instanceof WirelessConnectorTileEntity te)) {
                ModLog.LOGGER.debug("[GL] dropped SyncConnectorChannelPacket from {} — target not a wireless connector TE",
                        player.getName().getString());
                return;
            }
            RouterWirelessStorage storage = RouterWirelessStorage.get(serverLevel);
            if (channel.isEmpty()) {
                // 空串 = 断开：不把空串当频道名登记（防 storage 空键条目）。
                te.setChannel("");
                storage.remove(new RouterNetwork.DimPos(serverLevel, pos));
            } else {
                te.setChannel(channel);
                storage.setChannel(new RouterNetwork.DimPos(serverLevel, pos), channel);
            }
            te.setChanged();
            // ⚠ 关键（用户实测「连线要重启存档才显示」根因）：WirelessConnectorRenderer.render
            // 首行是 be.getChannel()（读客户端 BE 字段）——此前只改服务端 BE + broadcastWireless
            // （仅刷新成员表），客户端 BE 的 channel 仍为空 → BER 直接 return 不画线；重启后 BE 从
            // 区块存档加载才补上。必须把 BE 数据推给客户端（getUpdateTag 含 Channel 字段）。
            te.syncData();
            // 全服广播（联动 P-11a 客户端刷新点③）：其它客户端连线渲染新鲜度来源。
            BlockEvents.broadcastWireless(serverLevel);
        });
    }
}
