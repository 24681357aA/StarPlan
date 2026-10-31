package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 扳手绑定面高亮（P-11c① / RC-17 回填 stub）。
 *
 * <p>主手工厂扳手已绑定时：画出该扳手频道在管理器上的全部绑定面——抽出面橙色
 * {@code (1.0,0.62,0.17)}、输出面青色 {@code (0.24,0.80,0.95)}（与
 * {@code spawnFaceParticles:181} 粒子色一致）——每面 1×1 外扩 0.01 四边框 + 管理器中心
 * 到面中心连线。数据源零新包（客户端管理器 BE 的 getUpdateTag 全量数据，t3 结论）。</p>
 *
 * <p>渲染管线：{@code RenderLevelStageEvent} AFTER_TRANSLUCENT_BLOCKS 阶段 +
 * {@code RenderType.debugLineStrip()}（POSITION_COLOR）+ 相机相对平移 +
 * 每面独立 endBatch（strip 语义下多 loop 共 buffer 会互相连线，按面收批最稳，量级可接受）。</p>
 */
public class WrenchHighlightRenderer {
    private static final float[] EXTRACT_COLOR = {1.00F, 0.62F, 0.17F};
    private static final float[] OUTPUT_COLOR = {0.24F, 0.80F, 0.95F};
    /** 面外扩余量（1×1 → 1.02×1.02）。 */
    private static final float EXPAND = 0.01F;

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        ItemStack wrench = mc.player.getMainHandItem();
        if (!FactoryWrenchItem.isFactoryWrench(wrench) || !FactoryWrenchItem.isBound(wrench)) {
            return;
        }
        BlockPos managerPos = FactoryWrenchItem.getBoundPos(wrench);
        if (!(mc.level.getBlockEntity(managerPos) instanceof WirelessManagerTileEntity manager)) {
            return;
        }
        int channel = FactoryWrenchItem.getChannel(wrench);
        List<?> extracts = manager.getChannelFaces(channel, true);
        List<?> outputs = manager.getChannelFaces(channel, false);
        if (extracts.isEmpty() && outputs.isEmpty()) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f pose = poseStack.last().pose();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // 事件路径需显式收批（BER 外没有统一的 level renderer 收批时序保证）。
        drawFaces(pose, buffers, managerPos, extracts, EXTRACT_COLOR);
        drawFaces(pose, buffers, managerPos, outputs, OUTPUT_COLOR);

        poseStack.popPose();
    }

    /**
     * 每面一条 strip：管理器中心 → 角0 → 角1 → 角2 → 角3 → 角0（连线 + 闭合框，无杂线）。
     * 1.21.1 硬约束：每面 endBatch 会将 builder 从 startedBuilders 移除并 build() 收批，
     * 旧 consumer 随即失效（building=false）——每面必须重新 getBuffer，
     * 否则同频道 ≥2 绑定面时第二面首个顶点即抛 IllegalStateException("Not building!")。
     */
    private static void drawFaces(Matrix4f pose, MultiBufferSource.BufferSource buffers,
                                  BlockPos managerPos, List<?> faces, float[] rgb) {
        int r = (int) (rgb[0] * 255.0F);
        int g = (int) (rgb[1] * 255.0F);
        int b = (int) (rgb[2] * 255.0F);
        int a = 230;
        float mx = managerPos.getX() + 0.5F;
        float my = managerPos.getY() + 0.5F;
        float mz = managerPos.getZ() + 0.5F;
        for (Object obj : faces) {
            if (!(obj instanceof WirelessManagerTileEntity.FaceRef ref) || ref.side == null) {
                continue;
            }
            // 面中心（贴面外 0.002 防 z-fight）+ 面内两切向轴的半边长 0.5+EXPAND。
            Direction side = ref.side;
            Vec3 normal = new Vec3(side.getStepX(), side.getStepY(), side.getStepZ());
            Vec3 center = new Vec3(ref.pos.getX() + 0.5, ref.pos.getY() + 0.5, ref.pos.getZ() + 0.5)
                    .add(normal.scale(0.5 + 0.002));
            Vec3 u = tangent(side, true).scale(0.5 + EXPAND);
            Vec3 v = tangent(side, false).scale(0.5 + EXPAND);
            Vec3 c0 = center.add(u).add(v);
            Vec3 c1 = center.add(u.scale(-1)).add(v);
            Vec3 c2 = center.add(u.scale(-1)).add(v.scale(-1));
            Vec3 c3 = center.add(u).add(v.scale(-1));

            RenderType lines = RenderType.debugLineStrip(1.0D);
            VertexConsumer consumer = buffers.getBuffer(lines);
            consumer.addVertex(pose, (float) mx, (float) my, (float) mz).setColor(r, g, b, a);
            vertex(consumer, pose, c0, r, g, b, a);
            vertex(consumer, pose, c1, r, g, b, a);
            vertex(consumer, pose, c2, r, g, b, a);
            vertex(consumer, pose, c3, r, g, b, a);
            vertex(consumer, pose, c0, r, g, b, a);
            buffers.endBatch(lines);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f pose, Vec3 p, int r, int g, int b, int a) {
        consumer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    /** 面法线的一个切向轴（first=true 取 u，否则 v）——按 side 轴选择正交分量。 */
    private static Vec3 tangent(Direction side, boolean first) {
        return switch (side.getAxis()) {
            case X -> first ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
            case Y -> first ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
            case Z -> first ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        };
    }
}
