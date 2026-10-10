package com.tqls.starplan.generallogistics.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class GuiAnim {
    public static final long OPEN_MS = 280L;

    public static float easeOutCubic(float t) {
        if (t >= 1.0F) return 1.0F;
        float s = 1.0F - t;
        return 1.0F - s * s * s;
    }

    public static float openProgress(long startMillis) {
        float t = (float) (System.currentTimeMillis() - startMillis) / 280.0F;
        return easeOutCubic(t);
    }

    public static void pushOpenTransform(GuiGraphics gg, float open, int leftPos, int topPos, int guiW, int guiH) {
        if (open < 1.0F) {
            float cx = (float) leftPos + (float) guiW / 2.0F;
            float cy = (float) topPos + (float) guiH / 2.0F;
            float scale = 0.94F + 0.06F * open;
            gg.pose().pushPose();
            gg.pose().translate(cx, cy, 0.0F);
            gg.pose().scale(scale, scale, 1.0F);
            gg.pose().translate(-cx, -cy, 0.0F);
        }
    }

    public static void popOpenTransform(GuiGraphics gg, float open) {
        if (open < 1.0F) {
            gg.pose().popPose();
        }
    }

    public static void drawDim(GuiGraphics gg, int width, int height) {
        gg.fillGradient(0, 0, width, height, -1072689136, -804253680);
    }

    public static void drawFadeIn(GuiGraphics gg, float open, int width, int height) {
        if (open < 1.0F) {
            int alpha = (int) ((1.0F - open) * 230.0F);
            if (alpha > 0) {
                gg.fill(0, 0, width, height, alpha << 24);
            }
        }
    }

    public static float approach(float current, float target, float factor) {
        return Math.abs(current - target) < 0.05F ? target : current + (target - current) * factor;
    }

    private GuiAnim() {}
}
