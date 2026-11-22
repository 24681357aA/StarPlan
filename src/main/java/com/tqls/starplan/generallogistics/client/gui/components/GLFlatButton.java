package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * AE2 风格的宽形平面按钮（设计方案 v3 §2.1 要素 3）：
 * #413F54 暗底 + 浅色文字，hover 提亮 + accent 细描边——与 GLSettingButton 图标条同语言，
 * 用于「断开连接 / 创建新频率」等主动作行（GLIconStrip 竖列放不下的通栏动作）。
 *
 * <p>无 vanilla sprite 背景（renderWidget 全自绘平面），文字居中。
 * active=false 时底色压暗、文字降为次要色（WirelessConnectorScreen 断开按钮的
 * 「未连接时禁用」语义沿用 {@code setActive}）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class GLFlatButton extends AbstractButton {
    private final int accent;
    private final OnPress onPress;

    public GLFlatButton(int x, int y, int width, int height, Component message,
                        int accent, OnPress onPress) {
        super(x, y, width, height, message);
        this.accent = accent;
        this.onPress = onPress;
    }

    @Override
    public void onPress() {
        this.onPress.onPress(this);
    }

    @Override
    protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // 底色：hover/focus 提亮（BUTTON_BG 混 HIGHLIGHT 18%，GLIconTabs 选中态同参数）。
        int bg = isHoveredOrFocused()
                ? GLGuiColors.mix(GLGuiColors.BUTTON_BG, GLGuiColors.HIGHLIGHT, 0.18F)
                : GLGuiColors.BUTTON_BG;
        if (!this.active) {
            bg = GLGuiColors.mix(GLGuiColors.BUTTON_BG, GLGuiColors.CONTENT, 0.35F);
        }
        gg.fill(this.getX(), this.getY(),
                this.getX() + this.width, this.getY() + this.height, 0xFF000000 | bg);
        if (isHoveredOrFocused()) {
            gg.renderOutline(this.getX(), this.getY(), this.width, this.height,
                    0xFF000000 | this.accent);
        }
        int textColor = this.active ? GLGuiColors.TEXT_LIGHT : GLGuiColors.TEXT_SECONDARY;
        gg.drawCenteredString(Minecraft.getInstance().font, this.getMessage(),
                this.getX() + this.width / 2,
                this.getY() + (this.height - 8) / 2, textColor);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }

    @FunctionalInterface
    public interface OnPress {
        void onPress(GLFlatButton button);
    }
}
