package com.tqls.starplan.generallogistics.client.gui;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class GLButton extends Button {
    private final BooleanSupplier selected;
    private final Style style;
    private final IntSupplier accent;
    private float hoverT;
    private long pressTime = Long.MIN_VALUE;

    public GLButton(int x, int y, int width, int height, Component message, BooleanSupplier selected, OnPress onPress, Style style, IntSupplier accent) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.selected = selected;
        this.style = style;
        this.accent = accent;
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean sel = this.active && this.selected.getAsBoolean();
        boolean hovered = this.active && this.isHoveredOrFocused();
        this.hoverT = GuiAnim.approach(this.hoverT, hovered ? 1.0F : 0.0F, 0.35F);
        float pressScale = this.pressScale();
        if (pressScale < 1.0F) {
            float cx = (float) x + (float) w / 2.0F;
            float cy = (float) y + (float) h / 2.0F;
            gg.pose().pushPose();
            gg.pose().translate(cx, cy, 0.0F);
            gg.pose().scale(pressScale, pressScale, 1.0F);
            gg.pose().translate(-cx, -cy, 0.0F);
        }

        Font font = Minecraft.getInstance().font;
        int accentColor = this.accent.getAsInt();
        int overlay;
        switch (this.style) {
            case SEGMENT:
                overlay = sel ? -8421505 : lerpColor(-2039584, -1184275, this.hoverT);
                rect(gg, x, y, w, h, overlay, -6645094);
                gg.drawCenteredString(font, this.getMessage(), x + w / 2, y + (h - 8) / 2, sel ? -1 : lerpColor(-11513776, -13750738, this.hoverT));
                break;
            case TAB:
                overlay = sel ? -1 : lerpColor(-2500135, -1381654, this.hoverT);
                rect(gg, x, y, w, h, overlay, -6645094);
                gg.drawCenteredString(font, this.getMessage(), x + w / 2, y + (h - 8) / 2, sel ? -14671840 : lerpColor(-10461088, -12961222, this.hoverT));
                if (sel) {
                    gg.fill(x, y + h - 3, x + w, y + h, accentColor);
                }
                break;
            case ACCENT:
                if (sel) {
                    gg.fill(x, y, x + w, y + h, accentColor);
                    overlay = darken(accentColor);
                    gg.fill(x, y, x + w, y + 1, overlay);
                    gg.fill(x, y, x + 1, y + h, overlay);
                    gg.fill(x + w - 1, y, x + w, y + h, overlay);
                    gg.fill(x, y + h - 1, x + w, y + h, overlay);
                } else {
                    overlay = lerpColor(-2500135, -1184275, this.hoverT);
                    rect(gg, x, y, w, h, overlay, -6645094);
                    gg.drawCenteredString(font, this.getMessage(), x + w / 2, y + (h - 8) / 2, lerpColor(-12566464, -14671840, this.hoverT));
                }
                break;
            case TOGGLE:
                overlay = (int) (13.0F * this.hoverT);
                if (overlay > 0) {
                    gg.fill(x, y, x + w, y + h, overlay << 24);
                }
                int bx = x + 5;
                int by = y + (h - 9) / 2;
                gg.fill(bx, by, bx + 9, by + 9, sel ? accentColor : -855310);
                String msg = this.getMessage().getString();
                if (font.width(msg) > w - 26) {
                    msg = font.plainSubstrByWidth(msg, w - 26) + "...";
                }
                gg.drawString(font, msg, x + 19, y + (h - 8) / 2, sel ? -14671840 : -10461088, false);
        }

        if (pressScale < 1.0F) {
            gg.pose().popPose();
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        this.pressTime = System.currentTimeMillis();
        super.onClick(mouseX, mouseY);
    }

    private float pressScale() {
        long elapsed = System.currentTimeMillis() - this.pressTime;
        if (elapsed >= 0L && elapsed < 160L) {
            float t = (float) elapsed / 160.0F;
            float dip = t < 0.5F ? t * 2.0F : 1.0F - (t - 0.5F) * 2.0F;
            return 1.0F - 0.04F * dip;
        }
        return 1.0F;
    }

    private static int lerpColor(int a, int b, float t) {
        if (t <= 0.0F) return a;
        if (t >= 1.0F) return b;
        int ar = a >> 16 & 255;
        int ag = a >> 8 & 255;
        int ab = a & 255;
        int br = b >> 16 & 255;
        int bg = b >> 8 & 255;
        int bb = b & 255;
        int r = (int) ((float) ar + (float) (br - ar) * t);
        int g = (int) ((float) ag + (float) (bg - ag) * t);
        int bl = (int) ((float) ab + (float) (bb - ab) * t);
        return -16777216 | r << 16 | g << 8 | bl;
    }

    private static void rect(GuiGraphics gg, int x, int y, int w, int h, int fill, int border) {
        gg.fill(x, y, x + w, y + h, fill);
        gg.fill(x, y, x + w, y + 1, border);
        gg.fill(x, y, x + 1, y + h, border);
        gg.fill(x + w - 1, y, x + w, y + h, border);
        gg.fill(x, y + h - 1, x + w, y + h, border);
    }

    private static int darken(int color) {
        int r = color >> 16 & 255;
        int g = color >> 8 & 255;
        int b = color & 255;
        r = r * 3 / 4;
        g = g * 3 / 4;
        b = b * 3 / 4;
        return -16777216 | r << 16 | g << 8 | b;
    }

    public enum Style { SEGMENT, TAB, ACCENT, TOGGLE }
}
