package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.client.gui.RouterMenu;
import com.tqls.starplan.generallogistics.client.gui.WirelessChannelMenu;
import com.tqls.starplan.generallogistics.utils.ModLog;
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
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_router"));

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
            // 步骤 3.3（X6 后半，同步骤 1.8 模板）：玩家/内容/距离/GUI 归属/目标类型五道守卫。
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            BlockPos pos = msg.pos();
            CompoundTag cfg = msg.config();
            if (pos == null || cfg == null || cfg.isEmpty()) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                ModLog.LOGGER.debug("[GL] dropped SyncRouterPacket from {} — too far from {}", player.getName().getString(), pos);
                return;
            }
            // 阶段 3 偏差 3 收尾（t5 补充项 1）：无线频道 GUI 复用本包回传。
            // 归属：WirelessChannelMenu 指向同一 manager；目标：无线管理器 TE。
            // applyChannelConfig 内部自带 channel 1..64 校验与 Mode 钳位。
            if (player.containerMenu instanceof WirelessChannelMenu wm && wm.getManagerPos().equals(pos)) {
                Level wirelessLevel = player.level();
                BlockEntity wirelessBe = wirelessLevel.getBlockEntity(pos);
                if (wirelessBe instanceof WirelessManagerTileEntity manager) {
                    manager.applyChannelConfig(wm.getChannel(), cfg);
                    return;
                }
                ModLog.LOGGER.debug("[GL] dropped SyncRouterPacket from {} — target not a wireless manager TE", player.getName().getString());
                return;
            }
            // GUI 归属：只接受玩家当前打开的 RouterMenu 指向的路由器
            if (!(player.containerMenu instanceof RouterMenu menu) || !menu.getPos().equals(pos)) {
                ModLog.LOGGER.debug("[GL] dropped SyncRouterPacket from {} — no matching open GUI", player.getName().getString());
                return;
            }
            Level level = player.level();
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof RouterTileEntity router)) {
                ModLog.LOGGER.debug("[GL] dropped SyncRouterPacket from {} — target not a router TE", player.getName().getString());
                return;
            }
            router.applyConfig(cfg);
        });
    }
}
