package com.tqls.starplan.generallogistics.client.gui.components;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 底部状态行（设计方案 v3 §4）：#9A9FB4 深带 + 白字，图标 + 文字
 * （如"物品 · 已连接 · 均分"；图标随当前传输模式从 icons.png sprite 集取）。
 *
 * <p>标签过滤模式下可 {@link #setVisible(false)} 让位给 tag 列表。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLStatusLine implements Renderable {
    public static final int HEIGHT = 14;
    private static final int ICON_DRAW = 12;

    private final int x;
    private final int y;
    private final int width;
    /** 实际绘制高度（2026-11-28：不同屏的深带高度不同，如 pipe.png 是 13、wireless 是 14）。 */
    private final int height;
    private int iconIndex = -1;
    private Component text = Component.empty();
    private boolean visible = true;
    /** 是否绘制底色（2026-11-28 默认 false：贴图已手绘深带，代码不再叠画）。 */
    private boolean background = false;
    /**
     * 文字垂直微调（px，正=下移）。各屏深带高度/视觉重心不同，需要像素级对齐时用
     * {@link #setTextOffsetY(int)} 单独调，不改公共居中算法。
     */
    private int textOffsetY = 0;

    public void setBackground(boolean draw) {
        this.background = draw;
    }

    /** 文字垂直微调（px，正=下移，负=上移）。 */
    public void setTextOffsetY(int offsetY) {
        this.textOffsetY = offsetY;
    }

    /** @param x/y GUI 本地坐标。 */
    public GLStatusLine(int x, int y, int width) {
        this(x, y, width, HEIGHT);
    }

    /** 显式高度版（深带高度与默认 14 不符的屏用，如 pipe.png 深带高 13）。 */
    public GLStatusLine(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void setText(Component text) {
        this.text = text;
    }

    /** icons.png sprite 集索引；-1 表示无图标。 */
    public void setIconIndex(int spriteIndex) {
        this.iconIndex = spriteIndex;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) {
            return;
        }
        // 2026-11-28：默认不画底色——贴图（pipe.png 等）已手绘深带，代码再叠一层
        // TOOL_BG 是重复绘制。需要底色的旧屏可 setBackground(true)。
        if (this.background) {
            gg.fill(this.x, this.y, this.x + this.width, this.y + this.height,
                    0xFF000000 | GLGuiColors.TOOL_BG);
        }
        // 2026-11-23：状态行前置图标（icons.png sprite）已移除——文字已含「介质·连接·模式」
        // 全部信息，图标冗余；且 icons.png 已废弃（残留会读出品红）。只保留文字。
        int textX = this.x + 3;
        // 文字垂直居中：字体高 9，行高 height → 偏移 (height-9)/2，再叠加屏级微调。
        int textY = this.y + Math.max(1, (this.height - 9) / 2) + this.textOffsetY;
        gg.drawString(net.minecraft.client.Minecraft.getInstance().font, this.text, textX,
                textY, 0xFF000000 | GLGuiColors.HIGHLIGHT, false);
    }
}
