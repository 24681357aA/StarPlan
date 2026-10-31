package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 路由器组轮廓（P-11c② / RC-17 回填 stub）。
 *
 * <p>视线命中 {@code RouterBaseBlock} 时画出全组轮廓（金白 0xE8E8E8 半透明线框，
 * 每成员 1×1×1 外扩 0.01）。组发现走 {@link ClientRouterGroupCache}（独立客户端缓存，
 * <b>禁用 RouterNetwork.cachedGroup</b>——单机集成服共享 JVM 会污染服务端传输缓存）。</p>
 */
public class RouterGroupOutlineRenderer {
    private static final int R = 0xE8;
    private static final int G = 0xE8;
    private static final int B = 0xE8;
    private static final int A = 160;
    /** 1×1×1 外扩 0.01：半径 0.5 + 0.01。 */
    private static final float HALF = 0.51F;
    /**
     * 细管半宽：把每个立方体的 12 条棱各画成"十字细管"（每条棱两个互相垂直的薄 quad），
     * 单层几何实现粗线——GL core profile 下 glLineWidth>1 会被驱动忽略（线恒 1px，用户反馈"细了"），
     * 而三层同心框叠加又多此一举地占用顶点；十字管一次批绘、粗度可控且更省。
     */
    private static final float TUBE_HALF_WIDTH = 0.012F;

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.hitResult == null) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        if (!(mc.level.getBlockState(pos).getBlock()
                instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock)) {
            ClientRouterGroupCache.groupAt(mc.level, null);
            return;
        }
        List<BlockPos> group = ClientRouterGroupCache.groupAt(mc.level, pos);
        if (group.isEmpty()) {
            // 兜底（用户诉求）：孤立方块（组只有自身 / 缓存未命中）时也画其自身轮廓，
            // 保证"正常情况下"和相连时一样出现白边。
            group = java.util.List.of(pos);
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f pose = poseStack.last().pose();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (BlockPos member : group) {
            // 每方块一次批绘（单层）：12 条棱各画成十字细管（几何粗线，规避 glLineWidth 限制）。
            boolean isolated = isPhysicallyIsolated(member, group);
            int alpha = isolated ? 235 : 200;
            drawCubeQuads(pose, buffers, member, 0.502F, alpha);
        }

        poseStack.popPose();
    }

    /** 该方块在 group 内是否物理孤立（6 邻接不含其它成员）。孤立 → 加粗白框保证可见。 */
    private static boolean isPhysicallyIsolated(BlockPos pos, List<BlockPos> group) {
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            if (group.contains(pos.relative(dir))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 单层粗线框：把立方体 12 条棱各画成一个"十字细管"——每条棱沿两个垂直轴各展开一个薄 quad
     * （4 顶点），共 12×8=96 顶点、一次 {@code debugQuads} 批绘。任一视角都至少有一面可见，
     * 视觉上是约 0.024 格厚的白色粗框（远优于 glLineWidth 恒 1px，也比三层同心框省顶点）。
     */
    private static void drawCubeQuads(Matrix4f pose, MultiBufferSource.BufferSource buffers,
                                      BlockPos pos, float half, int alpha) {
        RenderType type = RenderType.debugQuads();
        VertexConsumer c = buffers.getBuffer(type);
        float cx = pos.getX() + 0.5F, cy = pos.getY() + 0.5F, cz = pos.getZ() + 0.5F;
        float x0 = cx - half, x1 = cx + half;
        float y0 = cy - half, y1 = cy + half;
        float z0 = cz - half, z1 = cz + half;
        float w = TUBE_HALF_WIDTH;
        // 沿 x 的 4 棱：两垂直展开轴 = y、z
        edge(c, pose, x0, y0, z0, x1, y0, z0, 0, 1, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x0, y0, z1, x1, y0, z1, 0, 1, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x0, y1, z0, x1, y1, z0, 0, 1, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x0, y1, z1, x1, y1, z1, 0, 1, 0, 0, 0, 1, w, alpha);
        // 沿 y 的 4 棱：展开轴 = x、z
        edge(c, pose, x0, y0, z0, x0, y1, z0, 1, 0, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x1, y0, z0, x1, y1, z0, 1, 0, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x0, y0, z1, x0, y1, z1, 1, 0, 0, 0, 0, 1, w, alpha);
        edge(c, pose, x1, y0, z1, x1, y1, z1, 1, 0, 0, 0, 0, 1, w, alpha);
        // 沿 z 的 4 棱：展开轴 = x、y
        edge(c, pose, x0, y0, z0, x0, y0, z1, 1, 0, 0, 0, 1, 0, w, alpha);
        edge(c, pose, x1, y0, z0, x1, y0, z1, 1, 0, 0, 0, 1, 0, w, alpha);
        edge(c, pose, x0, y1, z0, x0, y1, z1, 1, 0, 0, 0, 1, 0, w, alpha);
        edge(c, pose, x1, y1, z0, x1, y1, z1, 1, 0, 0, 0, 1, 0, w, alpha);
        // 单层：一次收批（endBatch 后旧 builder 失效，故每次绘制重新 getBuffer，这里只取一次、绘完即收）。
        buffers.endBatch(type);
    }

    /**
     * 一条棱 → 十字细管：沿 u、v 两个单位垂直轴各展开一个宽 2w 的薄 quad（各 4 顶点）。
     */
    private static void edge(VertexConsumer c, Matrix4f pose,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float ux, float uy, float uz, float vx, float vy, float vz,
                             float w, int alpha) {
        float u0 = ux * w, u1 = uy * w, u2 = uz * w;
        float v0 = vx * w, v1 = vy * w, v2 = vz * w;
        // quad A（沿 u 方向展开）
        c.addVertex(pose, ax - u0, ay - u1, az - u2).setColor(R, G, B, alpha);
        c.addVertex(pose, bx - u0, by - u1, bz - u2).setColor(R, G, B, alpha);
        c.addVertex(pose, bx + u0, by + u1, bz + u2).setColor(R, G, B, alpha);
        c.addVertex(pose, ax + u0, ay + u1, az + u2).setColor(R, G, B, alpha);
        // quad B（沿 v 方向展开，与 A 垂直）
        c.addVertex(pose, ax - v0, ay - v1, az - v2).setColor(R, G, B, alpha);
        c.addVertex(pose, bx - v0, by - v1, bz - v2).setColor(R, G, B, alpha);
        c.addVertex(pose, bx + v0, by + v1, bz + v2).setColor(R, G, B, alpha);
        c.addVertex(pose, ax + v0, ay + v1, az + v2).setColor(R, G, B, alpha);
    }
}
