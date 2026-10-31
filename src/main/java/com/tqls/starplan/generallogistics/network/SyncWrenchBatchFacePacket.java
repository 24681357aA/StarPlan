package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.events.BlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record SyncWrenchBatchFacePacket(List<BlockPos> positions, Direction face, boolean blocked) implements CustomPacketPayload {
    public static final Type<SyncWrenchBatchFacePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_wrench_batch_face"));

    public static final StreamCodec<FriendlyByteBuf, SyncWrenchBatchFacePacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncWrenchBatchFacePacket::write, SyncWrenchBatchFacePacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeInt(positions.size());
        for (BlockPos p : positions) buf.writeBlockPos(p);
        buf.writeEnum(face);
        buf.writeBoolean(blocked);
    }

    public static SyncWrenchBatchFacePacket decode(FriendlyByteBuf buf) {
        int size = buf.readInt();
        List<BlockPos> positions = new ArrayList<>(size);
        for (int i = 0; i < size; i++) positions.add(buf.readBlockPos());
        return new SyncWrenchBatchFacePacket(positions, buf.readEnum(Direction.class), buf.readBoolean());
    }

    public static void handle(SyncWrenchBatchFacePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            // 遗留项 A7（t3 审计）：Ctrl+工厂扳手批量绑面服务端实装——此前 TODO 吞包
            // （客户端发+播音效、服务端静默无效）。语义对齐单面路径
            // BlockEvents.setFactoryWrenchFace：绑定的管理器 TE 上按扳手频道 interactFace
            // 切换（blocked=shift → 抽出面，否则输出面）；ADDED 播粒子，REMOVED 静默；
            // 末尾 actionbar batch_done 汇总。
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            Level level = player.level();
            ItemStack wrench = player.getMainHandItem();
            if (!com.tqls.starplan.generallogistics.items.FactoryWrenchItem.isFactoryWrench(wrench)
                    || !com.tqls.starplan.generallogistics.items.FactoryWrenchItem.isBound(wrench)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "msg.general_logistics.wrench_not_bound"), true);
                return;
            }
            BlockPos bound = com.tqls.starplan.generallogistics.items.FactoryWrenchItem.getBoundPos(wrench);
            if (!(level.getBlockEntity(bound) instanceof WirelessManagerTileEntity te)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "msg.general_logistics.manager_missing"), true);
                return;
            }
            if (msg.positions() == null || msg.positions().isEmpty() || msg.face() == null) {
                return;
            }
            int channel = com.tqls.starplan.generallogistics.items.FactoryWrenchItem.getChannel(wrench);
            int changed = 0;
            // 防御性上限：客户端单次点击发 1 面，列表语义预留批量；伪造包最多处理 64 面。
            int cap = Math.min(msg.positions().size(), 64);
            for (int i = 0; i < cap; i++) {
                BlockPos pos = msg.positions().get(i);
                if (pos == null) {
                    continue;
                }
                if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                    continue;
                }
                WirelessManagerTileEntity.FaceResult result = te.interactFace(channel, pos, msg.face(), msg.blocked());
                if (result == WirelessManagerTileEntity.FaceResult.ADDED
                        || result == WirelessManagerTileEntity.FaceResult.REMOVED) {
                    changed++;
                }
                if (result == WirelessManagerTileEntity.FaceResult.ADDED
                        && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                    BlockEvents.spawnFaceParticles(serverLevel, pos, msg.face(), msg.blocked());
                }
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "msg.general_logistics.batch_done", changed), true);
        });
    }
}
