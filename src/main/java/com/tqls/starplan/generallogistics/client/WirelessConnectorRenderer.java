package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.util.Set;

/**
 * 无线连接器连线 BER（P-11b / RC-16 呈现层）。
 *
 * <p>同频道连接器之间画频道色连线：数据源 {@link ClientWirelessRegistry#connectorsOn}
 * （P-11a 快照，P-8 回传后 broadcastWireless 全服刷新）；跨维成员不画线。
 * 颜色 = 频道名 {@code hashCode()} 归一化色相，透明度 0.85。</p>
 *
 * <p><b>1.21.1 渲染管线硬约束</b>：{@code RenderType.debugLineStrip()}（POSITION_COLOR，
 * 无光照依赖）；每 {@code addVertex} 后必须紧跟 {@code setColor}（BufferBuilder 在下一个
 * addVertex 时校验上一顶点字段齐全，缺 Color 即抛 Missing elements——crash-2026-10-24 同源）；
 * buffer 取自共享 BufferSource，本渲染器显式 {@code endBatch(debugLineStrip)} 兜底。</p>
 */
@OnlyIn(Dist.CLIENT)
public class WirelessConnectorRenderer implements BlockEntityRenderer<WirelessConnectorTileEntity> {
    private static final float ALPHA = 0.85F;

    public WirelessConnectorRenderer(net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(@NotNull WirelessConnectorTileEntity be, float partialTick, @NotNull PoseStack poseStack,
                       @NotNull MultiBufferSource buffer, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        BlockPos bePos = be.getBlockPos();
        // 频道来源双保险（用户实测「连线要重启存档才显示」的健壮化）：
        // 优先客户端快照 ClientWirelessRegistry（SyncWirelessPacket 广播即时更新），
        // 回退 BE 字段（ClientboundBlockEntityDataPacket 同步，现在 setChannel 后也会补发 syncData）。
        String channel = ClientWirelessRegistry.channelAt(
                new RouterNetwork.DimPos(level.dimension(), bePos));
        if (channel == null || channel.isEmpty()) {
            channel = be.getChannel();
        }
        if (channel == null || channel.isEmpty()) {
            return;
        }
        Set<RouterNetwork.DimPos> members = ClientWirelessRegistry.connectorsOn(channel);
        if (members.isEmpty()) {
            return;
        }
        var dimension = level.dimension();
        int argb = channelColor(channel);
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        int a = (int) (ALPHA * 255.0F);

        VertexConsumer consumer = buffer.getBuffer(RenderType.debugLineStrip(1.0D));
        for (RouterNetwork.DimPos member : members) {
            if (!member.dim.equals(dimension) || member.pos.equals(bePos)) {
                continue;
            }
            // BE 局部坐标：本 BE 中心 → 成员中心（offset = memberPos - bePos，中心再加 0.5）。
            float x0 = 0.5F;
            float y0 = 0.5F;
            float z0 = 0.5F;
            float x1 = member.pos.getX() - bePos.getX() + 0.5F;
            float y1 = member.pos.getY() - bePos.getY() + 0.5F;
            float z1 = member.pos.getZ() - bePos.getZ() + 0.5F;
            consumer.addVertex(poseStack.last().pose(), x0, y0, z0).setColor(r, g, b, a);
            consumer.addVertex(poseStack.last().pose(), x1, y1, z1).setColor(r, g, b, a);
        }
        // 事件路径外（BER）也显式收批：debugLineStrip 独立 buffer，统一 endBatch 由
        // level renderer 处理时序不稳，这里兜底（若主循环已收批则本调用为幂等空操作）。
        if (buffer instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch(RenderType.debugLineStrip(1.0D));
        }
    }

    /** 频道名 → 稳定颜色（hash 归一化色相，S 0.75 / B 1.0）。 */
    static int channelColor(String channel) {
        float hue = (Math.abs(channel.hashCode() % 360)) / 360.0F;
        return Color.HSBtoRGB(hue, 0.75F, 1.0F) & 0xFFFFFF;
    }
}
