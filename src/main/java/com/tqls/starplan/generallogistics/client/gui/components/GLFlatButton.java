package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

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
    /** 独立贴图语义名（btn/<textureName>.png，值×2 格：常态/hover 横排）。 */
    private final String textureName;

    public GLFlatButton(int x, int y, int width, int height, Component message,
                        int accent, String textureName, OnPress onPress) {
        super(x, y, width, height, message);
        this.accent = accent;
        this.textureName = textureName;
        this.onPress = onPress;
    }

    @Override
    public void onPress() {
        this.onPress.onPress(this);
    }

    @Override
    protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // 2026-11-23：宽按钮也走独立贴图（btn/<name>.png，值×2 格：常态/hover 横排，
        // 单格 = 本按钮宽×高，整图 2W×H）。旧 btn.png/btn_hover.png 与纯色兜底已移除。
        boolean hovered = isHoveredOrFocused();
        int w = this.width;
        int h = this.height;
        gg.blit(GLSettingButton.buttonTextureByName(this.textureName), this.getX(), this.getY(),
                hovered ? w : 0, 0, w, h, w * 2, h);
        if (!this.active) {
            gg.fill(this.getX(), this.getY(),
                    this.getX() + w, this.getY() + h, 0x66000000);
        }
        int textColor = this.active ? GLGuiColors.TEXT_LIGHT : GLGuiColors.TEXT_SECONDARY;
        gg.drawCenteredString(Minecraft.getInstance().font, this.getMessage(),
                this.getX() + w / 2,
                this.getY() + (h - 8) / 2, textColor);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }

    @FunctionalInterface
    public interface OnPress {
        void onPress(GLFlatButton button);
    }
}
