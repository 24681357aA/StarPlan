package com.tqls.starplan.generallogistics.network;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.client.gui.PipeMenu;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.logic.PipeConfigSchema;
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

public record SyncFilterPacket(BlockPos pos, CompoundTag config) implements CustomPacketPayload {
    public static final Type<SyncFilterPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "sync_filter"));

    public static final StreamCodec<FriendlyByteBuf, SyncFilterPacket> STREAM_CODEC =
        StreamCodec.ofMember(SyncFilterPacket::write, SyncFilterPacket::decode);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNbt(config);
    }

    public static SyncFilterPacket decode(FriendlyByteBuf buf) {
        return new SyncFilterPacket(buf.readBlockPos(), buf.readNbt());
    }

    public static void handle(SyncFilterPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            // 步骤 1.8（X6）：C→S 包统一守卫——玩家、距离、GUI 归属、目标方块四重校验，
            // 任一不满足直接丢弃（伪造包无法改写任意管道过滤配置）。
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            BlockPos pos = msg.pos();
            CompoundTag cfg = msg.config();
            if (pos == null || !PipeConfigSchema.hasWritableContent(cfg)) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
                ModLog.LOGGER.debug("[GL] dropped SyncFilterPacket from {} — too far from {}", player.getName().getString(), pos);
                return;
            }
            // GUI 归属：只接受玩家当前打开的对应菜单指向的管道
            BlockPos menuPos;
            if (player.containerMenu instanceof PipeMenu m) {
                menuPos = m.getPos();
            } else if (player.containerMenu instanceof UniversalPipeMenu um) {
                menuPos = um.getPos();
            } else {
                ModLog.LOGGER.debug("[GL] dropped SyncFilterPacket from {} — no matching open GUI", player.getName().getString());
                return;
            }
            if (!menuPos.equals(pos)) {
                ModLog.LOGGER.debug("[GL] dropped SyncFilterPacket from {} — GUI pos mismatch", player.getName().getString());
                return;
            }
            Level level = player.level();
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof PipeTileEntity pipe)) {
                ModLog.LOGGER.debug("[GL] dropped SyncFilterPacket from {} — target not a pipe TE", player.getName().getString());
                return;
            }
            pipe.applyConfig(cfg);
        });
    }
}
