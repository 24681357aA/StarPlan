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
    private int iconIndex = -1;
    private Component text = Component.empty();
    private boolean visible = true;

    /** @param x/y GUI 本地坐标。 */
    public GLStatusLine(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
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
        gg.fill(this.x, this.y, this.x + this.width, this.y + HEIGHT,
                0xFF000000 | GLGuiColors.TOOL_BG);
        int textX = this.x + 3;
        if (this.iconIndex >= 0) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            // 11 参 blit：16×16 图标采样缩画为 12×12（14 高带内垂直居中）。
            gg.blit(GLSettingButton.ICONS, this.x + 2, this.y + 1, ICON_DRAW, ICON_DRAW,
                    this.iconIndex * GLSettingButton.ICON_SIZE, 0,
                    GLSettingButton.ICON_SIZE, GLSettingButton.ICON_SIZE,
                    GLSettingButton.TEX_W, GLSettingButton.TEX_H);
            textX = this.x + 2 + ICON_DRAW + 3;
        }
        gg.drawString(net.minecraft.client.Minecraft.getInstance().font, this.text, textX,
                this.y + 3, 0xFF000000 | GLGuiColors.HIGHLIGHT, false);
    }
}
