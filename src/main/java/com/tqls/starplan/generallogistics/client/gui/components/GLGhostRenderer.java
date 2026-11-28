package com.tqls.starplan.generallogistics.client.gui.components;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import org.lwjgl.opengl.GL11;

/**
 * 过滤 ghost 的 GUI 自绘渲染器（2026-11-23）。
 *
 * <p><b>为什么需要它</b>：过滤槽是 vanilla {@code Slot}，只能承载 {@link ItemStack}——
 * 物品 ghost 靠 {@code setGhostItem} 镜像进槽、由 vanilla 自动绘制；而流体/化学 ghost
 * 的镜像必须置空（ItemStack 装不下），因此没有呈现通道，表现为「标记成功但看不见」。
 * 本类补上自绘层。</p>
 *
 * <p><b>实现依据（均为源码实证）</b>：
 * <ul>
 *   <li>流体 = AE2 {@code FluidBlitter} 同款：{@link IClientFluidTypeExtensions#getStillTexture}
 *       + {@code InventoryMenu.BLOCK_ATLAS} sprite + {@code getTintColor} 染色；</li>
 *   <li>化学 = Mek 官方 {@code MekanismRenderer.getChemicalTexture} + 化学自身 tint
 *       （见软依赖隔离类 {@link GLChemicalIconRenderer}，仅 Mek 存在时加载）；</li>
 *   <li>绘制内核 = AE2 {@code Blitter.blit} 的中性实现：{@code POSITION_TEX_COLOR} QUADS +
 *       {@code GameRenderer::getPositionTexColorShader}（GUI 里自绘 atlas sprite 的通行做法）。</li>
 * </ul>
 *
 * <p>物品 ghost 不在此处理（返回 false，交给 vanilla 槽位渲染）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLGhostRenderer {

    private GLGhostRenderer() {
    }

    /** ghost 槽位内的图标边长（与 Slot 的 16×16 内区一致）。 */
    public static final int ICON_SIZE = 16;
    /** ghost 槽位步长（vanilla 槽 18px）。 */
    public static final int SLOT_STEP = 18;
    /** 槽内首个像素偏移（2026-11-23：改为 0——背景格内区已对齐 slot.x，ghost 直接画在 slot 坐标）。 */
    public static final int SLOT_INSET = 0;

    /**
     * 绘制单个 ghost（流体/化学）。返回 true 表示已自绘（调用方无需再做别的）；
     * 物品 ghost 与空 ghost 返回 false。
     */
    public static boolean drawGhost(GuiGraphics gg, Object ghost, int x, int y, int size) {
        if (ghost instanceof FluidStack fluid && !fluid.isEmpty()) {
            drawFluid(gg, fluid, x, y, size);
            return true;
        }
        if (ghost == null || ghost instanceof ItemStack) {
            return false;
        }
        // 其余 Object 只可能是化学栈（软依赖隔离：非 Mek 环境不加载该类）
        if (MekanismUtils.isMekanismInstalled()) {
            return GLChemicalIconRenderer.draw(gg, ghost, x, y, size);
        }
        return false;
    }

    /**
     * 按网格批量绘制 ghost（过滤槽 8×2 之类）。
     *
     * @param ghostAt ghost 取用函数（通常传 {@code menu::getGhost}），入参为槽下标
     */
    public static void drawGrid(GuiGraphics gg, java.util.function.IntFunction<Object> ghostAt,
                                int leftPos, int topPos, int ghostY, int cols, int rows) {
        drawGridScrolled(gg, ghostAt, leftPos, topPos, ghostY, cols, rows, 0);
    }

    /**
     * 带滚动偏移的 ghost 网格绘制（2026-11-28）。
     *
     * <p>可视 24 格对应数据区 {@code [scrollOffset*cols, (scrollOffset+rows)*cols)}，
     * 所以取数据时索引要加偏移——否则滚动后画出来的还是第 1 页的 ghost。</p>
     *
     * @param scrollOffset 当前滚动偏移（首行索引）
     */
    public static void drawGridScrolled(GuiGraphics gg, java.util.function.IntFunction<Object> ghostAt,
                                        int leftPos, int topPos, int ghostY, int cols, int rows,
                                        int scrollOffset) {
        int base = scrollOffset * cols;
        for (int i = 0; i < cols * rows; i++) {
            Object ghost = ghostAt.apply(base + i);
            if (ghost == null) {
                continue;
            }
            int x = leftPos + 8 + (i % cols) * SLOT_STEP + SLOT_INSET;
            int y = topPos + ghostY + (i / cols) * SLOT_STEP + SLOT_INSET;
            drawGhost(gg, ghost, x, y, ICON_SIZE);
        }
    }

    /**
     * ghost 的 hover tooltip：只显示介质名（过滤是「条件标记」，不关心量——
     * 与 AE2 终端显示库存量不同，勿混淆）。
     * 坐标用 GUI 局部系（renderLabels 已 translate）。
     */
    public static void drawTooltip(GuiGraphics gg, net.minecraft.client.gui.Font font,
                                   Object ghost, int localX, int localY) {
        if (ghost instanceof FluidStack fluid && !fluid.isEmpty()) {
            gg.renderTooltip(font, fluid.getHoverName(), localX, localY);
            return;
        }
        if (ghost != null && !(ghost instanceof ItemStack) && MekanismUtils.isMekanismInstalled()) {
            GLChemicalIconRenderer.tooltip(gg, font, ghost, localX, localY);
        }
    }

    /** 流体绘制：still texture sprite + tint（AE2 FluidBlitter 语义，blending=false 得实心槽）。 */    public static void drawFluid(GuiGraphics gg, FluidStack stack, int x, int y, int size) {
        var attributes = IClientFluidTypeExtensions.of(stack.getFluid());
        var sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(attributes.getStillTexture(stack));
        int tint = attributes.getTintColor(stack);
        drawAtlasSprite(gg, sprite, x, y, size, tint, false);
    }

    /**
     * 把 atlas sprite 画成 {@code size×size} 方块并染色。
     *
     * @param argb  染色（ARGB；alpha 为 0 时按不透明处理，流体/化学贴图常见无 alpha 通道）
     * @param blend true = 标准 alpha 混合；false = 关闭混合（槽位需要实心，AE2 同款处理）
     */
    public static void drawAtlasSprite(GuiGraphics gg, TextureAtlasSprite sprite,
                                       int x, int y, int size, int argb, boolean blend) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, sprite.atlasLocation());

        float a = ((argb >> 24) & 0xFF) / 255.0F;
        if (a <= 0.0F) {
            a = 1.0F;
        }
        float r = ((argb >> 16) & 0xFF) / 255.0F;
        float g = ((argb >> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;

        var pose = gg.pose().last().pose();
        float x2 = x + size;
        float y2 = y + size;
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        buffer.addVertex(pose, x, y2, 0).setUv(u0, v1).setColor(r, g, b, a);
        buffer.addVertex(pose, x2, y2, 0).setUv(u1, v1).setColor(r, g, b, a);
        buffer.addVertex(pose, x2, y, 0).setUv(u1, v0).setColor(r, g, b, a);
        buffer.addVertex(pose, x, y, 0).setUv(u0, v0).setColor(r, g, b, a);

        if (blend) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        } else {
            RenderSystem.disableBlend();
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        // 恢复 GUI 常态混合，避免影响后续 vanilla 槽位/文字渲染。
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
