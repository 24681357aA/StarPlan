package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * 扳手绑定面高亮（参考版完整效果，移植到 1.21.1 NeoForge）。
 *
 * <p>手持工厂扳手且已绑定管理器时：①管理器本体橙色呼吸边框；②抽出面橙色半透明填充+线框；
 * ③输出面青色半透明填充+线框；④正看着的面白色预览；按住 Ctrl 预览整组同类方块指向面。</p>
 *
 * <p><b>渲染阶段 {@code AFTER_TRANSLUCENT_BLOCKS}，且每次绘制（每个面/每个管理器）都重新
 * {@code getBuffer} → 画 → 立即 {@code endBatch}（每轮重新取 buffer）。</b>切勿一次 getBuffer
 * 多处复用后统一 endBatch，也勿用 AFTER_PARTICLES——1.21.1 下那样会拿到已结束的 BufferBuilder，
 * 首顶点即抛 IllegalStateException: Not building!（实测崩溃 crash-2026-10-31_19.17.59）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class WrenchHighlightRenderer {
    private static final double POINT_FILL_OFFSET = 0.01D;
    private static final double EXTRACT_FILL_OFFSET = 0.02D;
    private static final double OUTPUT_FILL_OFFSET = 0.03D;
    private static final double FRAME_EXTRA = 0.004D;

    private static final float[] MANAGER_COLOR = {1.0F, 0.72F, 0.2F};
    private static final float[] EXTRACT_COLOR = {1.0F, 0.62F, 0.17F};
    private static final float[] OUTPUT_COLOR = {0.24F, 0.8F, 0.95F};
    private static final float[] POINT_COLOR = {1.0F, 1.0F, 1.0F};

    private static final float FACE_ALPHA = 0.45F;
    private static final float FRAME_ALPHA = 0.95F;
    private static final float PREVIEW_FILL_ALPHA = 0.16F;
    private static final float PREVIEW_FRAME_ALPHA = 0.8F;
    private static final float POINT_ALPHA = 0.3F;

    private static final long BATCH_SCAN_TICKS = 5L;
    private static final RenderType FACE_QUADS;
    private static final RenderType EDGE_LINES;

    private static BlockPos cachedBatchStart;
    private static long cachedBatchStamp = Long.MIN_VALUE;
    private static List<BlockPos> cachedBatchGroup = List.of();

    private WrenchHighlightRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        ItemStack wrench = mc.player.getMainHandItem();
        if (!FactoryWrenchItem.isFactoryWrench(wrench)) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();
        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f matrix = poseStack.last().pose();

        // ① 正看着的面：白色预览（Ctrl = 整组同类型；已属于该频道则只画框）
        HitResult hitResult = mc.hitResult;
        if (hitResult instanceof BlockHitResult hit && hit.getType() == Type.BLOCK
                && !level.getBlockState(hit.getBlockPos()).isAir()) {
            if (Screen.hasControlDown()) {
                for (BlockPos p : batchGroup(level, hit.getBlockPos())) {
                    drawFaceLayer(buffers, matrix, p, hit.getDirection(), POINT_FILL_OFFSET,
                            POINT_COLOR, PREVIEW_FILL_ALPHA, PREVIEW_FRAME_ALPHA);
                }
            } else {
                boolean pointedIsChannelFace = false;
                BlockPos bound0 = FactoryWrenchItem.getBoundPos(wrench);
                if (bound0 != null && level.getBlockEntity(bound0) instanceof WirelessManagerTileEntity te) {
                    int channel0 = FactoryWrenchItem.getChannel(wrench);
                    WirelessManagerTileEntity.FaceRef pointed =
                            new WirelessManagerTileEntity.FaceRef(hit.getBlockPos(), hit.getDirection());
                    pointedIsChannelFace = te.getChannelFaces(channel0, true).contains(pointed)
                            || te.getChannelFaces(channel0, false).contains(pointed);
                }
                if (pointedIsChannelFace) {
                    drawFaceFrame(buffers, matrix, hit.getBlockPos(), hit.getDirection(), 0.014D, POINT_COLOR, FRAME_ALPHA);
                } else {
                    drawFaceQuad(buffers, matrix, hit.getBlockPos(), hit.getDirection(), POINT_FILL_OFFSET, POINT_COLOR, POINT_ALPHA);
                    drawFaceFrame(buffers, matrix, hit.getBlockPos(), hit.getDirection(), 0.014D, POINT_COLOR, FRAME_ALPHA);
                }
            }
        }

        // ② 已绑定的管理器：本体呼吸边框 + 抽出/输出面填充+框
        BlockPos bound = FactoryWrenchItem.getBoundPos(wrench);
        if (bound != null && level.getBlockState(bound).getBlock() instanceof WirelessManagerBlock) {
            float breathe = 0.72F + 0.28F * (0.5F + 0.5F * (float) Math.sin((double) level.getGameTime() * 0.045D));
            drawBlockEdges(buffers, matrix, bound, MANAGER_COLOR, breathe);
            if (level.getBlockEntity(bound) instanceof WirelessManagerTileEntity te) {
                int channel = FactoryWrenchItem.getChannel(wrench);
                drawFaceLayerList(buffers, matrix, level, te.getChannelFaces(channel, true), EXTRACT_FILL_OFFSET, EXTRACT_COLOR);
                drawFaceLayerList(buffers, matrix, level, te.getChannelFaces(channel, false), OUTPUT_FILL_OFFSET, OUTPUT_COLOR);
            }
        }

        poseStack.popPose();
    }

    private static void drawFaceLayerList(BufferSource buffers, Matrix4f matrix,
                                          Level level, List<?> faces, double fillOffset, float[] color) {
        for (Object obj : faces) {
            if (!(obj instanceof WirelessManagerTileEntity.FaceRef face) || face.side() == null) {
                continue;
            }
            if (!level.getBlockState(face.pos()).isAir()) {
                drawFaceLayer(buffers, matrix, face.pos(), face.side(), fillOffset, color, FACE_ALPHA, FRAME_ALPHA);
            }
        }
    }

    private static void drawFaceLayer(BufferSource buffers, Matrix4f matrix,
                                      BlockPos pos, Direction side, double fillOffset, float[] rgb,
                                      float fillAlpha, float frameAlpha) {
        drawFaceQuad(buffers, matrix, pos, side, fillOffset, rgb, fillAlpha);
        drawFaceFrame(buffers, matrix, pos, side, fillOffset + FRAME_EXTRA, rgb, frameAlpha);
    }

    /** 每次绘制独立 getBuffer→画→endBatch（防 Not building!）。 */
    private static void drawFaceQuad(BufferSource buffers, Matrix4f matrix, BlockPos pos, Direction side,
                                     double off, float[] rgb, float alpha) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        VertexConsumer c = buffers.getBuffer(FACE_QUADS);
        switch (side) {
            case DOWN -> emitQuad(c, matrix, x, y - off, z, x + 1.0D, y - off, z, x + 1.0D, y - off, z + 1.0D, x, y - off, z + 1.0D, rgb, alpha);
            case UP -> emitQuad(c, matrix, x, y + 1.0D + off, z, x + 1.0D, y + 1.0D + off, z, x + 1.0D, y + 1.0D + off, z + 1.0D, x, y + 1.0D + off, z + 1.0D, rgb, alpha);
            case NORTH -> emitQuad(c, matrix, x, y, z - off, x + 1.0D, y, z - off, x + 1.0D, y + 1.0D, z - off, x, y + 1.0D, z - off, rgb, alpha);
            case SOUTH -> emitQuad(c, matrix, x, y, z + 1.0D + off, x + 1.0D, y, z + 1.0D + off, x + 1.0D, y + 1.0D, z + 1.0D + off, x, y + 1.0D, z + 1.0D + off, rgb, alpha);
            case WEST -> emitQuad(c, matrix, x - off, y, z, x - off, y + 1.0D, z, x - off, y + 1.0D, z + 1.0D, x - off, y, z + 1.0D, rgb, alpha);
            case EAST -> emitQuad(c, matrix, x + 1.0D + off, y, z, x + 1.0D + off, y + 1.0D, z, x + 1.0D + off, y + 1.0D, z + 1.0D, x + 1.0D + off, y, z + 1.0D, rgb, alpha);
            default -> { }
        }
        buffers.endBatch(FACE_QUADS);
    }

    private static void drawFaceFrame(BufferSource buffers, Matrix4f matrix, BlockPos pos, Direction side,
                                      double off, float[] rgb, float alpha) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        VertexConsumer c = buffers.getBuffer(EDGE_LINES);
        switch (side) {
            case DOWN -> frame(c, matrix, x, y - off, z, x + 1.0D, y - off, z, x + 1.0D, y - off, z + 1.0D, x, y - off, z + 1.0D, rgb, alpha);
            case UP -> frame(c, matrix, x, y + 1.0D + off, z, x + 1.0D, y + 1.0D + off, z, x + 1.0D, y + 1.0D + off, z + 1.0D, x, y + 1.0D + off, z + 1.0D, rgb, alpha);
            case NORTH -> frame(c, matrix, x, y, z - off, x + 1.0D, y, z - off, x + 1.0D, y + 1.0D, z - off, x, y + 1.0D, z - off, rgb, alpha);
            case SOUTH -> frame(c, matrix, x, y, z + 1.0D + off, x + 1.0D, y, z + 1.0D + off, x + 1.0D, y + 1.0D, z + 1.0D + off, x, y + 1.0D, z + 1.0D + off, rgb, alpha);
            case WEST -> frame(c, matrix, x - off, y, z, x - off, y + 1.0D, z, x - off, y + 1.0D, z + 1.0D, x - off, y, z + 1.0D, rgb, alpha);
            case EAST -> frame(c, matrix, x + 1.0D + off, y, z, x + 1.0D + off, y + 1.0D, z, x + 1.0D + off, y + 1.0D, z + 1.0D, x + 1.0D + off, y, z + 1.0D, rgb, alpha);
            default -> { }
        }
        buffers.endBatch(EDGE_LINES);
    }

    private static void frame(VertexConsumer consumer, Matrix4f matrix,
                              double x0, double y0, double z0, double x1, double y1, double z1,
                              double x2, double y2, double z2, double x3, double y3, double z3,
                              float[] rgb, float alpha) {
        emitLine(consumer, matrix, x0, y0, z0, x1, y1, z1, x1 - x0, y1 - y0, z1 - z0, rgb, alpha);
        emitLine(consumer, matrix, x1, y1, z1, x2, y2, z2, x2 - x1, y2 - y1, z2 - z1, rgb, alpha);
        emitLine(consumer, matrix, x2, y2, z2, x3, y3, z3, x3 - x2, y3 - y2, z3 - z2, rgb, alpha);
        emitLine(consumer, matrix, x3, y3, z3, x0, y0, z0, x0 - x3, y0 - y3, z0 - z3, rgb, alpha);
    }

    private static void drawBlockEdges(BufferSource buffers, Matrix4f matrix, BlockPos pos, float[] color, float alpha) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        VertexConsumer c = buffers.getBuffer(EDGE_LINES);
        edge(c, matrix, pos, x, y, z, x + 1.0D, y, z, color, alpha);
        edge(c, matrix, pos, x, y + 1.0D, z, x + 1.0D, y + 1.0D, z, color, alpha);
        edge(c, matrix, pos, x, y, z + 1.0D, x + 1.0D, y, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x, y + 1.0D, z + 1.0D, x + 1.0D, y + 1.0D, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x, y, z, x, y + 1.0D, z, color, alpha);
        edge(c, matrix, pos, x + 1.0D, y, z, x + 1.0D, y + 1.0D, z, color, alpha);
        edge(c, matrix, pos, x, y, z + 1.0D, x, y + 1.0D, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x + 1.0D, y, z + 1.0D, x + 1.0D, y + 1.0D, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x, y, z, x, y, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x + 1.0D, y, z, x + 1.0D, y, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x, y + 1.0D, z, x, y + 1.0D, z + 1.0D, color, alpha);
        edge(c, matrix, pos, x + 1.0D, y + 1.0D, z, x + 1.0D, y + 1.0D, z + 1.0D, color, alpha);
        buffers.endBatch(EDGE_LINES);
    }

    private static void edge(VertexConsumer consumer, Matrix4f matrix, BlockPos pos,
                             double x0, double y0, double z0, double x1, double y1, double z1,
                             float[] color, float alpha) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double ox;
        double oy;
        double oz;
        if (Math.abs(dx) >= 0.9D) {
            ox = 0.0D;
            oy = y0 < (double) pos.getY() + 0.5D ? -1.0D : 1.0D;
            oz = z0 < (double) pos.getZ() + 0.5D ? -1.0D : 1.0D;
        } else if (Math.abs(dy) >= 0.9D) {
            ox = x0 < (double) pos.getX() + 0.5D ? -1.0D : 1.0D;
            oy = 0.0D;
            oz = z0 < (double) pos.getZ() + 0.5D ? -1.0D : 1.0D;
        } else {
            ox = x0 < (double) pos.getX() + 0.5D ? -1.0D : 1.0D;
            oy = y0 < (double) pos.getY() + 0.5D ? -1.0D : 1.0D;
            oz = 0.0D;
        }
        double inv = 1.0D / Math.sqrt(ox * ox + oy * oy + oz * oz);
        emitLine(consumer, matrix,
                x0 + ox * inv * FRAME_EXTRA, y0 + oy * inv * FRAME_EXTRA, z0 + oz * inv * FRAME_EXTRA,
                x1 + ox * inv * FRAME_EXTRA, y1 + oy * inv * FRAME_EXTRA, z1 + oz * inv * FRAME_EXTRA,
                dx, dy, dz, color, alpha);
    }

    private static void emitQuad(VertexConsumer consumer, Matrix4f matrix,
                                 double x0, double y0, double z0, double x1, double y1, double z1,
                                 double x2, double y2, double z2, double x3, double y3, double z3,
                                 float[] rgb, float alpha) {
        consumer.addVertex(matrix, (float) x0, (float) y0, (float) z0).setColor(rgb[0], rgb[1], rgb[2], alpha);
        consumer.addVertex(matrix, (float) x1, (float) y1, (float) z1).setColor(rgb[0], rgb[1], rgb[2], alpha);
        consumer.addVertex(matrix, (float) x2, (float) y2, (float) z2).setColor(rgb[0], rgb[1], rgb[2], alpha);
        consumer.addVertex(matrix, (float) x3, (float) y3, (float) z3).setColor(rgb[0], rgb[1], rgb[2], alpha);
    }

    private static void emitLine(VertexConsumer consumer, Matrix4f matrix,
                                 double x0, double y0, double z0, double x1, double y1, double z1,
                                 double nx, double ny, double nz, float[] rgb, float alpha) {
        Vector3f dir = new Vector3f((float) nx, (float) ny, (float) nz);
        matrix.transformDirection(dir);
        consumer.addVertex(matrix, (float) x0, (float) y0, (float) z0).setColor(rgb[0], rgb[1], rgb[2], alpha).setNormal(dir.x(), dir.y(), dir.z());
        consumer.addVertex(matrix, (float) x1, (float) y1, (float) z1).setColor(rgb[0], rgb[1], rgb[2], alpha).setNormal(dir.x(), dir.y(), dir.z());
    }

    /** Ctrl 批量：以起点为首、BFS 收集相连同类方块（上限 256），5 tick 缓存。 */
    /** 无缓存整组计算（6向同 Block flood-fill，上限256）——供客户端右键批量设面调用，避开渲染缓存干扰。 */
    static List<BlockPos> computeBatchGroup(Level level, BlockPos start) {
        Block block = level.getBlockState(start).getBlock();
        List<BlockPos> group = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        group.add(start);
        seen.add(start.asLong());
        queue.add(start);
        while (!queue.isEmpty() && group.size() < 256) {
            BlockPos cur = queue.poll();
            for (Direction dir : Direction.values()) {
                if (group.size() >= 256) {
                    break;
                }
                BlockPos next = cur.relative(dir);
                if (seen.add(next.asLong()) && level.getBlockState(next).getBlock() == block) {
                    group.add(next);
                    queue.add(next);
                }
            }
        }
        return group;
    }

    static List<BlockPos> batchGroup(Level level, BlockPos start) {
        long now = level.getGameTime();
        if (!start.equals(cachedBatchStart) || now - cachedBatchStamp >= BATCH_SCAN_TICKS) {
            cachedBatchStart = start;
            cachedBatchStamp = now;
            cachedBatchGroup = computeBatchGroup(level, start);
        }
        return cachedBatchGroup;
    }

    static {
        FACE_QUADS = RenderType.create("general_logistics_wrench_face",
                DefaultVertexFormat.POSITION_COLOR, Mode.QUADS, 256, false, false,
                CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false));
        EDGE_LINES = RenderType.create("general_logistics_wrench_edges",
                DefaultVertexFormat.POSITION_COLOR_NORMAL, Mode.LINES, 256, false, false,
                CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3.0D)))
                        .createCompositeState(false));
    }
}
