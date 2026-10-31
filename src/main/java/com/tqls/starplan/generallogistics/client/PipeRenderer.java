package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 管道方块实体渲染器（步骤 1.4，X4②）：把"该面正在抽取"这一面级状态画成面片 overlay。
 *
 * <p>为什么用 BER 而不是 blockstate 变体：{@code extractingSides} 是 6 面独立布尔、不在
 * BlockState 里，加属性会让 4 个管道方块状态翻倍并要走 {@code setValue} 全链；而客户端 TE 经
 * 步骤 1.3 的 {@code sendBlockUpdated} + {@code getUpdateTag} 已实时拿到该数组。</p>
 *
 * <p>几何与 UV 照搬 {@code assets/starplan/models/block/pipe_extract.json} 的 element
 * （{@code from [4,4,0] to [12,12,2]}：north 面 {@code uv [0,0,16,16]} 用抽取贴图，其余面用管道本体贴图），
 * 4 个管道子类只覆写 {@link #modelPath()}。</p>
 */
@OnlyIn(Dist.CLIENT)
public abstract class PipeRenderer implements BlockEntityRenderer<PipeTileEntity> {
    /** pipe_extract.json：面内两轴 [4,12]/16，向外厚度 [0,2]/16。 */
    private static final float MIN = 4.0F / 16.0F;
    private static final float MAX = 12.0F / 16.0F;
    private static final float DEPTH = 2.0F / 16.0F;
    /**
     * 沿面法线外推方块的量，避免与管道本体面片 z-fighting。
     * 问题6b（P-6b/RC-5）：旧值 0.001（1.20.1 旧实现同值）在远距深度量化下裕量不足；
     * P-6a 修正后 NORTH 盖（z=0）与本体 part 端面（z=0）构成零距离共面，必须外推分离。
     * 0.004 ≈ 0.064px，视觉不可察且对 24bit 深度缓冲分离充分；可按目检在 0.002~0.005 微调。
     * （方案 B glPolygonOffset 否决：shard 构造器 protected 需 AT；方案 C draw 序否决：
     * LEQUAL 深度测试不受绘制顺序豁免。）
     */
    private static final float Z_FIGHT_EPS = 0.004F;

    /** 问题5（P-5）：missing 贴图一次性告警去重（实例字段——BER 每方块实例化，重进世界自然重置）。 */
    private final java.util.Set<ResourceLocation> warnedMissing = new java.util.HashSet<>();

    /** 子类覆写：本管道的模型 path（{@code assets/starplan/models/block/<path>.json}）。 */
    protected abstract String modelPath();

    @Override
    public void render(@NotNull PipeTileEntity tileEntity, float partialTick, @NotNull PoseStack poseStack,
                       @NotNull MultiBufferSource buffer, int light, int overlay) {
        boolean[] extracting = tileEntity.extractingSides();
        TextureAtlasSprite body = null;
        TextureAtlasSprite extract = null;
        VertexConsumer consumer = null;
        for (Direction dir : Direction.values()) {
            if (!extracting[dir.get3DDataValue()]) {
                continue;
            }
            if (consumer == null) {
                body = sprite(modelPath());
                extract = sprite(modelPath() + "_extract");
                if (body == null || extract == null) {
                    return;
                }
                consumer = buffer.getBuffer(RenderType.cutout());
            }
            renderExtractFace(dir, poseStack, consumer, body, extract, light, overlay);
        }
    }

    /** 把整体旋转到该面朝外，再画与 pipe_extract.json 同形的 6 个面片。 */
    private void renderExtractFace(Direction dir, PoseStack poseStack, VertexConsumer consumer,
                                   TextureAtlasSprite body, TextureAtlasSprite extract, int light, int overlay) {
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.mulPose(rotationFor(dir));
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        Matrix4f pose = poseStack.last().pose();

        // north = 管口盖（z=0 管口平面，extract 贴图整 UV）——问题6a：旧版 z=bTo=0.125 内凹。
        face(pose, consumer, Direction.NORTH, 0.0F, DEPTH, extract, 0.0F, 0.0F, 16.0F, 16.0F, light, overlay);
        // south = 内壁（z=DEPTH，body 名义 8x8）
        face(pose, consumer, Direction.SOUTH, DEPTH, 0.0F, body, 0.0F, 0.0F, 8.0F, 8.0F, light, overlay);
        // west/east = 盒两侧壁（x=MIN/MAX 写死，2px 薄条；名义 UV 2x8，P-6a 顶点序修正后不再镜像）
        face(pose, consumer, Direction.WEST, 0.0F, DEPTH, body, 0.0F, 0.0F, 2.0F, 8.0F, light, overlay);
        face(pose, consumer, Direction.EAST, DEPTH, 0.0F, body, 0.0F, 0.0F, 2.0F, 8.0F, light, overlay);
        // down/up = 盒上下壁（y=MIN/MAX 写死，2px 薄条；名义 UV 8x2；json rotation:90 不复刻——
        // 2px 窄条无方向语义，t2 §2.4 注 2 有意取舍）
        face(pose, consumer, Direction.DOWN, 0.0F, DEPTH, body, 0.0F, 0.0F, 8.0F, 2.0F, light, overlay);
        face(pose, consumer, Direction.UP, DEPTH, 0.0F, body, 0.0F, 0.0F, 8.0F, 2.0F, light, overlay);

        poseStack.popPose();
    }

    /**
     * 画一个方块的"模型面"（局部坐标：面朝 north）。
     *
     * <p>顶点顺序与 UV 索引对齐 vanilla {@code FaceInfo}（DOWN/UP/NORTH/SOUTH/WEST/EAST 的 4 个
     * {@code VertexInfo}）与 {@code BlockFaceUV#getU/getV}：uv 记作 (u0,v0,u1,v1)，四顶点 uv 依次为
     * {@code (u0,v0),(u0,v1),(u1,v1),(u1,v0)}。</p>
     *
     * <p><b>顶点字段写入顺序（1.21.1 硬约束）</b>：所有字段 setters 必须紧跟在<b>本顶点</b>的
     * {@code addVertex} 之后、下一个 {@code addVertex} 之前完成——{@code BufferBuilder} 在
     * {@code beginVertex}（即下一次 {@code addVertex}）时校验上一顶点字段是否齐全，缺 Color 即抛
     * {@code IllegalStateException: Missing elements in vertex: Color}（crash-2026-10-24_22.33.36）。
     * 旧写法把 {@code setColor} 提到循环外，对第 1 个顶点而言是"先设色后 addVertex"（该次 setColor
     * 落在上一顶点/无顶点区间，被忽略），第一个 {@code addVertex} 后没有任何 setters →
     * 第 2 个顶点 begin 时校验失败崩溃。改为链式 per-vertex 写全六个字段。</p>
     *
     * @param bFrom 厚度轴上该面所在平面（盖面 NORTH/SOUTH 取 z=bFrom；壁面厚度端点之一）
     * @param bTo   厚度轴另一端点（仅壁面使用）
     */
    private static void face(Matrix4f pose, VertexConsumer consumer, Direction facing, float bFrom, float bTo,
                             TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, int light, int overlay) {
        // 问题6a（P-6a/t2 R-1）：几何契约——局部系（north 朝外）里盒子 = x∈[MIN,MAX],
        // y∈[MIN,MAX], z∈[0,DEPTH]（pipe_extract.json [4,4,0]→[12,12,2]）。
        // 盖面（NORTH/SOUTH）用 bFrom 承载 z；侧壁面外轴写死 MIN/MAX，厚度轴端点由 bFrom/bTo 表达。
        // 顶点序按 winding 叉积验证法线朝外（草案 DOWN/UP/EAST 三行法线反向/坐标错位已按契约重推），
        // UV 配对 [(u0,v0),(u0,v1),(u1,v1),(u1,v0)] 随顶点序不再镜像。
        float[][] corners = switch (facing) {
            // NORTH 盖：z=bFrom(=0) 管口平面，法线 -z
            case NORTH -> new float[][]{{MAX, MAX, bFrom}, {MAX, MIN, bFrom}, {MIN, MIN, bFrom}, {MIN, MAX, bFrom}};
            // SOUTH 内壁：z=bFrom(=DEPTH)，法线 +z
            case SOUTH -> new float[][]{{MIN, MAX, bFrom}, {MIN, MIN, bFrom}, {MAX, MIN, bFrom}, {MAX, MAX, bFrom}};
            // WEST 壁：x=MIN 写死，厚度轴 z∈{bFrom,bTo}，法线 -x
            case WEST -> new float[][]{{MIN, MAX, bFrom}, {MIN, MIN, bFrom}, {MIN, MIN, bTo}, {MIN, MAX, bTo}};
            // EAST 壁：x=MAX 写死，法线 +x（观察者在东侧看 -x，屏幕右方=-z → u 沿 -z）
            case EAST -> new float[][]{{MAX, MAX, bFrom}, {MAX, MIN, bFrom}, {MAX, MIN, bTo}, {MAX, MAX, bTo}};
            // DOWN 壁：y=MIN 写死，法线 -y
            case DOWN -> new float[][]{{MIN, MIN, bTo}, {MIN, MIN, bFrom}, {MAX, MIN, bFrom}, {MAX, MIN, bTo}};
            // UP 壁：y=MAX 写死，法线 +y
            case UP -> new float[][]{{MIN, MAX, bTo}, {MIN, MAX, bFrom}, {MAX, MAX, bFrom}, {MAX, MAX, bTo}};
        };
        float su0 = sprite.getU(u0 / 16.0F);
        float sv0 = sprite.getV(v0 / 16.0F);
        float su1 = sprite.getU(u1 / 16.0F);
        float sv1 = sprite.getV(v1 / 16.0F);
        float[] uv = {su0, sv0, su0, sv1, su1, sv1, su1, sv0};
        float nx = facing.getStepX();
        float ny = facing.getStepY();
        float nz = facing.getStepZ();
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(pose,
                    corners[i][0] + nx * Z_FIGHT_EPS,
                    corners[i][1] + ny * Z_FIGHT_EPS,
                    corners[i][2] + nz * Z_FIGHT_EPS)
                    .setColor(255, 255, 255, 255)
                    .setUv(uv[i * 2], uv[i * 2 + 1])
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(nx, ny, nz);
        }
    }

    /**
     * 问题5（P-5 / RC-3）：从方块图集取精灵——模型 path 是<b>模型路径</b>不是贴图 id，
     * 图集烘焙 id 带 {@code block/} 前缀（{@code starplan:block/item_pipe[_extract]}）；
     * 旧实现直接查 {@code starplan:item_pipe} 恒 miss，且 MissingTextureAtlasSprite 实例
     * 通过空值检查 → 粉/黑棋盘格。修复：拼 {@code block/} 前缀 + missing 判定（warn 一次）。
     * 实例方法（warnedMissing 随 BER 生命周期）。
     */
    private TextureAtlasSprite sprite(String path) {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("starplan", "block/" + path);
        TextureAtlasSprite s = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(rl);
        // 1.21.1 API 事实（javap 实证）：MissingTextureAtlasSprite 是独立 final 类、
        // 不再继承 TextureAtlasSprite——missing 精灵以基类实例从图集返回，
        // instanceof 判定不编译（诊断 RC-3 的建议无效）；公开判定 = contents().name()
        // 与 missingno 位置比较。
        if (s.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())) {
            if (warnedMissing.add(rl)) {
                com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.warn(
                        "[GL] PipeRenderer: sprite not in block atlas: {} (extract overlay skipped)", rl);
            }
            return null;
        }
        return s;
    }

    private static Quaternionf rotationFor(Direction direction) {
        return switch (direction) {
            case SOUTH -> Axis.YP.rotationDegrees(180.0F);
            case EAST -> Axis.YP.rotationDegrees(270.0F);
            case WEST -> Axis.YP.rotationDegrees(90.0F);
            case UP -> Axis.XP.rotationDegrees(90.0F);
            case DOWN -> Axis.XP.rotationDegrees(270.0F);
            default -> new Quaternionf();
        };
    }
}
