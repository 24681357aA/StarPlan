package com.tqls.starplan.generallogistics.compat.jade;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import snownee.jade.api.ui.Element;
import snownee.jade.overlay.DisplayHelper;

/**
 * 自研能量条（仿 Mekanism EnergyElement 观感，但<b>不依赖任何 Mekanism 类</b>，无 MEK 也能用）：
 * 矩形边框 + 按比例填充 + <b>1.0 标准字号</b>文字居中叠加（避开 Jade 进度条内嵌文字的 0.75 缩放模糊）。
 * 仅客户端使用。
 */
@OnlyIn(Dist.CLIENT)
public final class EnergyBarElement extends Element {
    private static final int HEIGHT = 12;
    private static final int BG_FRAME = 0xFF3A3A3A;   // 外框
    private static final int BG_EMPTY = 0xFF202020;   // 空槽底
    private static final int FILL = 0xFF36C43A;       // 填充（绿，仿 Mek）
    private static final int TEXT_COLOR = 0xFFFFFFFF;

    private final float progress; // 0..1
    private final Component text;
    private int width = -1;

    public EnergyBarElement(float progress, Component text) {
        this.progress = Math.max(0.0F, Math.min(1.0F, progress));
        this.text = text;
    }

    private int width() {
        if (width < 0) {
            width = Math.max(96, DisplayHelper.font().width(text) + 10);
        }
        return width;
    }

    @Override
    public Vec2 getSize() {
        return new Vec2(width(), HEIGHT);
    }

    @Override
    public void render(GuiGraphics g, float rawX, float rawY, float maxX, float maxY) {
        int x = Mth.floor(rawX);
        int y = Mth.floor(rawY);
        int w = width();
        int h = HEIGHT;
        // 外框
        DisplayHelper.fill(g, x, y, x + w, y + h, BG_FRAME);
        // 空槽底
        DisplayHelper.fill(g, x + 1, y + 1, x + w - 1, y + h - 1, BG_EMPTY);
        // 按比例填充
        float innerW = (w - 2);
        float filled = innerW * progress;
        if (filled >= 1.0F) {
            DisplayHelper.fill(g, x + 1, y + 1, x + 1 + filled, y + h - 1, FILL);
        }
        // 1.0 标准字号文字居中叠加（带阴影，清晰）
        Font font = DisplayHelper.font();
        int tw = font.width(text);
        int tx = x + (w - tw) / 2;
        int ty = y + (h - 8) / 2;
        g.drawString(font, text, tx, ty, TEXT_COLOR, true);
    }
}
