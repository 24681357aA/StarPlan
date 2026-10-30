package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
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
    /** 沿面法线外推 1/1000 方块，避免与管道本体面片 z-fighting（1.20.1 旧实现同值）。 */
    private static final float Z_FIGHT_EPS = 0.001F;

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

        // north = 朝外面（b 轴 0 → DEPTH，uv 0,0,16,16，抽取贴图）
        face(pose, consumer, Direction.NORTH, 0.0F, DEPTH, extract, 0.0F, 0.0F, 16.0F, 16.0F, light, overlay);
        // south = 背面（b 轴 DEPTH → 0，uv 0,0,8,8）
        face(pose, consumer, Direction.SOUTH, DEPTH, 0.0F, body, 0.0F, 0.0F, 8.0F, 8.0F, light, overlay);
        // east/west = 两侧（b 轴 = x，uv 0,0,2,8）
        face(pose, consumer, Direction.EAST, DEPTH, 0.0F, body, 0.0F, 0.0F, 2.0F, 8.0F, light, overlay);
        face(pose, consumer, Direction.WEST, 0.0F, DEPTH, body, 0.0F, 0.0F, 2.0F, 8.0F, light, overlay);
        // up/down = 上下（b 轴 = y，json 带 rotation 90 → 8x2）
        face(pose, consumer, Direction.UP, 0.0F, DEPTH, body, 0.0F, 0.0F, 8.0F, 2.0F, light, overlay);
        face(pose, consumer, Direction.DOWN, DEPTH, 0.0F, body, 0.0F, 0.0F, 8.0F, 2.0F, light, overlay);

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
     * @param bFrom 厚度轴起点（DEPTH 表示背面）
     * @param bTo   厚度轴终点（0 表示朝外面）
     */
    private static void face(Matrix4f pose, VertexConsumer consumer, Direction facing, float bFrom, float bTo,
                             TextureAtlasSprite sprite, float u0, float v0, float u1, float v1, int light, int overlay) {
        float[][] corners = switch (facing) {
            case DOWN -> new float[][]{{MIN, bFrom, MAX}, {MIN, bFrom, MIN}, {MAX, bFrom, MIN}, {MAX, bFrom, MAX}};
            case UP -> new float[][]{{MIN, bTo, MIN}, {MIN, bTo, MAX}, {MAX, bTo, MAX}, {MAX, bTo, MIN}};
            case NORTH -> new float[][]{{MAX, MAX, bTo}, {MAX, MIN, bTo}, {MIN, MIN, bTo}, {MIN, MAX, bTo}};
            case SOUTH -> new float[][]{{MIN, MAX, bFrom}, {MIN, MIN, bFrom}, {MAX, MIN, bFrom}, {MAX, MAX, bFrom}};
            case WEST -> new float[][]{{bFrom, MAX, MIN}, {bFrom, MIN, MIN}, {bFrom, MIN, MAX}, {bFrom, MAX, MAX}};
            case EAST -> new float[][]{{bTo, MAX, MAX}, {bTo, MIN, MAX}, {bTo, MIN, MIN}, {bTo, MAX, MIN}};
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

    /** 从方块图集取精灵；客户端资源未就绪/缺失时返回 null，由调用方跳过（不让渲染期抛异常）。 */
    private static TextureAtlasSprite sprite(String path) {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("starplan", path);
        try {
            // InventoryMenu.BLOCK_ATLAS 是方块图集正式常量（TextureAtlas.LOCATION_BLOCKS 已弃用）
            return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(rl);
        } catch (RuntimeException e) {
            return null;
        }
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
