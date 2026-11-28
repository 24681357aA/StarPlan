package com.tqls.starplan.generallogistics.client.gui.components;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * GL GUI AE2 风格色板（设计方案 v3 §3，AE2 贴图像素实测值）。
 *
 * <p><b>与贴图的关系</b>（2026-11-28）：GUI 背景 PNG 由作者手绘，本类色板供
 * <b>代码自绘元素</b>（盖板 fill、行条目、状态点、滚动条轨道等）使用。
 * 手绘 PNG 与代码自绘用同一套色值时，改色需同时调整 PNG 与本类——两处必须保持一致。</p>
 *
 * <p>约定：常量为 24 位 RGB（{@code 0xRRGGBB}，可直接喂 drawString 系）；
 * 传给 {@code GuiGraphics.fill} / {@code renderOutline} 等 ARGB API 时按
 * {@code 0xFF000000 | COLOR} 补 alpha。{@link #mix} 同样按 24 位 RGB 插值。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLGuiColors {
    /** 窗体面板主底（AE2 terminal 面板实测）。 */
    public static final int PANEL = 0xADB0C4;
    /** 内容浅区 / 槽底（AE2 槽位格实测）。 */
    public static final int CONTENT = 0xCBCCD4;
    /** 高光边 / 外框亮线 / 状态行白字。 */
    public static final int HIGHLIGHT = 0xF2F2F2;
    /** 工具深带（图标条 / 状态行底，AE2 terminal 底部深带实测）。 */
    public static final int TOOL_BG = 0x9A9FB4;
    /** 按钮方块底 / 图标底 / 外框暗线。 */
    public static final int BUTTON_BG = 0x413F54;
    /** 细分隔线（过渡）。 */
    public static final int DIVIDER = 0x878FA5;
    /** 正文深字（浅底深字，renderLabels 全部用本色）。 */
    public static final int TEXT_MAIN = 0x2F2F3A;
    /** 次要文字。 */
    public static final int TEXT_SECONDARY = 0x565A6E;
    /** 浅色文字（暗底元素用：GLFlatButton/GLStatusLine 深带上的文字，对齐 AE2 浅图标色）。 */
    public static final int TEXT_LIGHT = 0xDFE3EA;
    /** 槽位上/左暗描边（vanilla 浅槽样式的暗边，取中间调）。 */
    public static final int SLOT_DARK = 0x696D88;

    /** accent 5 色（蓝=物品管道 / 青=通用管道 / 金=路由器 / 珊瑚红=无线连接器 / 紫=无线频道）。 */
    public static final int ACCENT_BLUE = 0x4A9CED;
    public static final int ACCENT_TEAL = 0x2BBFA3;
    public static final int ACCENT_GOLD = 0xE8A33D;
    public static final int ACCENT_CORAL = 0xE06C75;
    public static final int ACCENT_PURPLE = 0xB58CE8;

    /** 状态点（对齐 AE2 states.png 红绿）。 */
    public static final int STATUS_OK = 0x3E9E46;
    public static final int STATUS_OFF = 0x696D88;
    public static final int STATUS_ERROR = 0xC33333;

    private GLGuiColors() {
    }

    /** c1→c2 线性插值（24 位 RGB，t∈[0,1]；用于 hover 提亮等）。 */
    public static int mix(int c1, int c2, float t) {
        int r = Math.round(((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = Math.round(((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return (r << 16) | (g << 8) | b;
    }
}
