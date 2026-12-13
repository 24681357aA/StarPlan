package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 信息行列表（设计方案 v3 §2.1 要素 2，概览页式「左标签 | 右值」行条目）：
 * 每行独立浅灰底 {@link GLGuiColors#CONTENT #CBCCD4} + 细描边
 * {@link GLGuiColors#SLOT_DARK}，行高 14，左标签深字 / 右值可彩色
 * （值 {@link Component} 自带 style 颜色即生效），支持状态点（5×5 方点，画在值左侧）。
 *
 * <p>布局容器（本身不是控件、无交互）：宿主 Screen 在 renderBg 里手动 render
 * （PipeScreen 的 iconStrip/statusLine 同款），逐行 {@link #addRow} 填充，
 * 复用前 {@link #clear()}。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLInfoRows implements Renderable {
    public static final int ROW_H = 14;
    private static final int DOT = 5;

    private record Row(Component label, Component value, int dotColor) {
    }

    private final int x;
    private final int y;
    private final int width;
    private final List<Row> rows = new ArrayList<>();
    /** 行底贴图（null = 代码画浅灰底 + 细描边，旧行为）。 */
    private net.minecraft.resources.ResourceLocation rowTex;
    private int rowTexW, rowTexH, rowSrcX, rowSrcY, rowW, rowH;
    /** 行高（默认 ROW_H；空间受限的屏可调小，让行底不溢出洞区）。 */
    private int rowHeight = ROW_H;
    /** 可视行数（默认不限；设了就只渲染 [scroll, scroll+visibleRows)）。 */
    private int visibleRows = Integer.MAX_VALUE;
    /** 滚动偏移（首行索引）。 */
    private int scroll;
    /** 行背景横条的水平偏移（px，正值右移；仅供微调背景，文字不受影响）。 */
    private int bgOffsetX;

    /** 背景横条相对文字的额外水平偏移（px）。文字位置不变，只挪背景。 */
    public void setBgOffsetX(int dx) {
        this.bgOffsetX = dx;
    }

    public void setRowHeight(int h) {
        this.rowHeight = Math.max(1, h);
    }

    public void setVisibleRows(int n) {
        this.visibleRows = Math.max(1, n);
    }

    public int getScroll() {
        return this.scroll;
    }

    public int maxScroll() {
        return Math.max(0, this.rows.size() - this.visibleRows);
    }

    public void setScroll(int s) {
        this.scroll = Math.clamp(s, 0, maxScroll());
    }

    /** 设置行底贴图（通用贴图行底素材，2026-12-04）：给出贴图真实尺寸与源矩形。 */
    public void setRowTexture(net.minecraft.resources.ResourceLocation tex, int texW, int texH,
                              int srcX, int srcY, int w, int h) {
        this.rowTex = tex;
        this.rowTexW = texW;
        this.rowTexH = texH;
        this.rowSrcX = srcX;
        this.rowSrcY = srcY;
        this.rowW = w;
        this.rowH = h;
    }

    /** @param x/y 绝对屏坐标（宿主传 {@code leftPos + 7, topPos + 16} 之类）。 */
    public GLInfoRows(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    /** 追加一行（右值原色）。 */
    public void addRow(Component label, Component value) {
        addRow(label, value, -1);
    }

    /**
     * 追加一行（带状态点）。@param dotColor 24 位 RGB（0xRRGGBB），-1 表示无点。
     */
    public void addRow(Component label, Component value, int dotColor) {
        this.rows.add(new Row(label, value, dotColor));
    }

    public void clear() {
        this.rows.clear();
    }

    public int getRowCount() {
        return this.rows.size();
    }

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        int shown = Math.clamp(this.rows.size() - this.scroll, 0, this.visibleRows);
        for (int i = 0; i < shown; i++) {
            Row row = this.rows.get(this.scroll + i);
            int ry = this.y + i * this.rowHeight;
            int bgX = this.x + this.bgOffsetX;
            if (this.rowTex != null) {
                // 行底贴图（通用贴图素材）优先；高度取行高，保证行间不重叠。
                gg.blit(this.rowTex, bgX, ry, this.rowSrcX, this.rowSrcY, this.rowW, this.rowH,
                        this.rowTexW, this.rowTexH);
            } else {
                // 每行独立浅灰底 + 细描边（AE2 平面细线原则，无渐变）。
                gg.fill(bgX, ry, bgX + this.width, ry + this.rowHeight,
                        0xFF000000 | GLGuiColors.CONTENT);
                gg.renderOutline(bgX, ry, this.width, this.rowHeight, 0xFF000000 | GLGuiColors.SLOT_DARK);
            }
            gg.drawString(font, row.label(), this.x + 3, ry + 3,
                    0xFF000000 | GLGuiColors.TEXT_SECONDARY, false);
            // 右值右对齐；带状态点时点画在值文字左侧。
            int valueW = font.width(row.value());
            int valueX = this.x + this.width - 3 - valueW;
            if (row.dotColor() >= 0) {
                gg.fill(valueX - DOT - 2, ry + (ROW_H - DOT) / 2, valueX - 2,
                        ry + (ROW_H - DOT) / 2 + DOT, 0xFF000000 | row.dotColor());
            }
            // drawString 保留 Component 自带 style 颜色（调用方以 withStyle 传彩色值）。
            gg.drawString(font, row.value(), valueX, ry + 3,
                    0xFF000000 | GLGuiColors.TEXT_MAIN, false);
        }
    }
}
