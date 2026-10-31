package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;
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
 * 遗留项 A8：无线频道 GUI 频道切换（C→S）。
 *
 * <p>此前管理器 64 频道只能靠扳手逐个重绑打开（WirelessChannelScreen 标题恒为打开时频道）。
 * 客户端 prev/next 按钮发送本包 → 服务端校验后 {@code WirelessManagerBlock.openChannelGui}
 * 重开目标频道 GUI（openMenu 自动完成界面重同步，无需 S→C 专用包）。</p>
 *
 * <p>安全：五道守卫（玩家/距离/GUI 归属/目标类型/钳位 1..64）——与被 H2 封印的
 * SyncManagerChannelPacket（死注册包，恒拒收）无关，本包只做「切换打开哪个频道」，
 * 不接受任何配置写入。</p>
 */
public record SwitchManagerChannelPacket(BlockPos pos, int channel) implements CustomPacketPayload {
    public static final Type<SwitchManagerChannelPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "switch_manager_channel"));

    public static final StreamCodec<FriendlyByteBuf, SwitchManagerChannelPacket> STREAM_CODEC =
            StreamCodec.ofMember(SwitchManagerChannelPacket::write, SwitchManagerChannelPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(channel);
    }

    public static SwitchManagerChannelPacket decode(FriendlyByteBuf buf) {
        return new SwitchManagerChannelPacket(buf.readBlockPos(), buf.readInt());
    }

    public static void handle(SwitchManagerChannelPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            BlockPos pos = msg.pos();
            if (pos == null) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                ModLog.LOGGER.debug("[GL] dropped SwitchManagerChannelPacket from {} — too far from {}",
                        player.getName().getString(), pos);
                return;
            }
            // GUI 归属：只接受玩家当前打开的 WirelessChannelMenu 指向的管理器。
            if (!(player.containerMenu instanceof WirelessChannelMenu menu) || !menu.getManagerPos().equals(pos)) {
                ModLog.LOGGER.debug("[GL] dropped SwitchManagerChannelPacket from {} — no matching open GUI",
                        player.getName().getString());
                return;
            }
            if (!(player.level() instanceof ServerLevel serverLevel)
                    || !(serverLevel.getBlockEntity(pos) instanceof WirelessManagerTileEntity te)) {
                return;
            }
            int channel = Math.max(1, Math.min(64, msg.channel()));
            if (channel == menu.getChannel()) {
                return;
            }
            // 重开目标频道 GUI（openMenu 完成重同步；ensureChannel 保证频道存在）。
            WirelessManagerBlock.openChannelGui(player, pos, channel);
        });
    }
}
