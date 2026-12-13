package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 面板上缘之外的横排图标方块页签（设计方案 v3 §2.1 要素 1，AE 系附属参考图实证）：
 * 独立于面板本体的工具栏，每页签 18×18 深色方块（#413F54，AE2 设置按钮同款）+
 * 16×16 图标（icons.png sprite 集），选中态 accent 描边 + 底色提亮，hover 亮色描边。
 *
 * <p>渲染在面板上边框之外（构造传负 y 偏移，如 {@code topPos - 18}）——GuiGraphics
 * 不裁剪面板外绘制。点击处理由宿主 Screen 通过 {@link #tabAt(double, double)} 命中测试后
 * 调 {@link #setSelected(String)}；tooltip 由宿主在 renderLabels 里用
 * {@link #tooltipAt(double, double)} 取命中页签的标签绘制（GLSettingButton 同款模式，
 * 组件不自持 tooltip 生命周期）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLIconTabs implements Renderable {
    public static final int TAB_W = 16;
    public static final int TAB_H = 17;
    public static final int STEP = 20;

    /** 单个页签：稳定 id + icons.png sprite 索引 + tooltip（页签名）。 */
    public record Tab(String id, int spriteIndex, Component tooltip) {
    }

    /**
     * 自定义渲染样式（2026-12-03）：从主背景贴图取「页签底 + 图标」两段 blit，
     * 取代旧的 {@code btn/media.png} 整张按钮图方案。{@code tex} 为 Supplier，
     * 以便宿主按当前过滤模式动态返回 router_list / router_tag。
     *
     * <p>坐标语义：底与图标各 4 格横排，第 i 格 srcX = 起点 + i*step；
     * 常态/选中用不同的 srcY（常态底在上、选中底在下；图标同理）。</p>
     */
    public record Style(java.util.function.Supplier<net.minecraft.resources.ResourceLocation> tex,
                        int texW, int texH,
                        int baseSrcX0, int baseNormSrcY, int baseSelSrcY, int baseSrcStep,
                        int iconSrcX0, int iconNormSrcY, int iconSelSrcY,
                        int cellW, int cellH) {
    }

    private final int x;
    private final int y;
    private final List<Tab> tabs;
    private final int accent;
    private String selectedId;
    /** 实例尺寸（旧屏用 TAB_W/TAB_H/STEP；新样式可自定义）。 */
    private final int tabW;
    private final int tabH;
    private final int step;
    /** 自定义渲染样式；null = 沿用旧 btn/media.png 方案。 */
    private final Style style;
    /** 贴图起始格偏移（2026-12-04）：源矩形从第 cellOffset 格开始取。
     *  GL_General_GUI 顶部有 4 格（列表/物品/流体/气体），只有 3 个页签的屏（通用管道/无线频道）
     *  从第 2 格（物品）起取，避免把第 1 格的「列表」图标当成物品页签。 */
    private int cellOffset;

    /** 设置贴图起始格偏移（0 起），返回 this 便于链式调用。 */
    public GLIconTabs setCellOffset(int offset) {
        this.cellOffset = Math.max(0, offset);
        return this;
    }

    /** @param x/y 绝对屏坐标（宿主传 {@code leftPos + n, topPos - 18} 之类，y 可为负）。 */
    public GLIconTabs(int x, int y, List<Tab> tabs, String selectedId, int accent) {
        this(x, y, tabs, selectedId, accent, TAB_W, TAB_H, STEP, null);
    }

    /** 自定义尺寸 + 可选自定义渲染样式（style 为 null 时用旧 btn/media 方案）。 */
    public GLIconTabs(int x, int y, List<Tab> tabs, String selectedId, int accent,
                      int tabW, int tabH, int step, Style style) {
        this.x = x;
        this.y = y;
        this.tabs = List.copyOf(tabs);
        this.selectedId = selectedId;
        this.accent = accent;
        this.tabW = tabW;
        this.tabH = tabH;
        this.step = step;
        this.style = style;
    }

    public void setSelected(String id) {
        this.selectedId = id;
    }

    public String getSelected() {
        return this.selectedId;
    }

    /** 页签下标 → 稳定 id（越界返回 null，宿主切页用）。 */
    public String getId(int index) {
        return (index >= 0 && index < this.tabs.size()) ? this.tabs.get(index).id() : null;
    }

    /** 屏幕坐标命中测试：返回页签下标，未命中返回 -1（宿主接点击用）。 */
    public int tabAt(double mouseX, double mouseY) {
        if (mouseY < this.y || mouseY >= this.y + this.tabH) {
            return -1;
        }
        for (int i = 0; i < this.tabs.size(); i++) {
            int tx = this.x + i * this.step;
            if (mouseX >= tx && mouseX < tx + this.tabW) {
                return i;
            }
        }
        return -1;
    }

    /** 命中页签的 tooltip（未命中返回 null，宿主 renderLabels 用）。 */
    public Component tooltipAt(double mouseX, double mouseY) {
        int hit = tabAt(mouseX, mouseY);
        return hit >= 0 ? this.tabs.get(hit).tooltip() : null;
    }

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // 新样式：从主背景贴图取「页签底 + 图标」两段 blit（2026-12-03）。
        if (this.style != null) {
            renderStyled(gg, mouseX, mouseY);
            return;
        }
        for (int i = 0; i < this.tabs.size(); i++) {
            Tab tab = this.tabs.get(i);
            int tx = this.x + i * this.step;
            boolean selected = tab.id().equals(this.selectedId);
            boolean hovered = mouseX >= tx && mouseY >= this.y
                    && mouseX < tx + this.tabW && mouseY < this.y + this.tabH;
            // 2026-11-23：页签复用「按钮贴图」——item/fluid/gas 复用 media.png 对应值，
            // overview 用 tab_overview.png；u=(值序号*2 + (选中|hovered?1:0))*16。
            // 选中态由贴图自带的选中格表现，不再额外画描边框（用户已确认）。
            String tabTexName;
            int tabValueIdx;
            switch (tab.id()) {
                case "item" -> { tabTexName = "media"; tabValueIdx = 0; }
                case "fluid" -> { tabTexName = "media"; tabValueIdx = 1; }
                case "gas" -> { tabTexName = "media"; tabValueIdx = 2; }
                default -> { tabTexName = "tab_overview"; tabValueIdx = 0; }
            }
            int u = (tabValueIdx * 2 + ((selected || hovered) ? 1 : 0)) * GLSettingButton.BTN_W;
            gg.blit(GLSettingButton.buttonTextureByName(tabTexName), tx, this.y, u, 0,
                    GLSettingButton.BTN_W, GLSettingButton.BTN_H,
                    GLSettingButton.buttonTextureWidth(tabTexName), GLSettingButton.BTN_H);
        }
    }

    /** 新样式渲染：常态格（可选）+ 选中格覆盖 + 图标层，三段 blit。 */
    private void renderStyled(GuiGraphics gg, int mouseX, int mouseY) {
        Style s = this.style;
        var tex = s.tex().get();
        for (int i = 0; i < this.tabs.size(); i++) {
            Tab tab = this.tabs.get(i);
            int tx = this.x + i * this.step;
            boolean selected = tab.id().equals(this.selectedId);
            int srcX = s.baseSrcX0() + (i + this.cellOffset) * s.baseSrcStep();
            // 常态格：baseNormSrcY < 0 表示宿主整图已画出常态格，此处不再叠加。
            // 2026-12-03 修正：之前常态/选中两层都画，且 step 22 与贴图真实格距 23 不符，
            // 叠加层逐格左移累积错位，露出发底图的暗框（用户实测「4 个按钮状态不对」）。
            if (s.baseNormSrcY() >= 0) {
                gg.blit(tex, tx, this.y, srcX, s.baseNormSrcY(),
                        s.cellW(), s.cellH(), s.texW(), s.texH());
            }
            // 选中态：只覆盖内容区（贴图常态外框与选中外框同为 413F54，保留外框即天然对齐）。
            // hover 不再换图——用户明确要求「鼠标划过不该亮」，只保留 tooltip。
            if (selected) {
                gg.blit(tex, tx, this.y, srcX, s.baseSelSrcY(),
                        s.cellW(), s.cellH(), s.texW(), s.texH());
            }
            // 图标层：iconSrcX0 >= 0 才画（-1 = 页签底与图标一体，无需独立图标层）。
            if (s.iconSrcX0() >= 0) {
                int iconSrcY = selected ? s.iconSelSrcY() : s.iconNormSrcY();
                gg.blit(tex, tx, this.y, s.iconSrcX0() + (i + this.cellOffset) * s.baseSrcStep(), iconSrcY,
                        s.cellW(), s.cellH(), s.texW(), s.texH());
            }
        }
    }

    /** 宿主 renderLabels 画页签 tooltip 的便捷入口（GLSettingButton 同款模式）。 */
    public void renderTooltip(GuiGraphics gg, int mouseX, int mouseY) {
        Component tip = tooltipAt(mouseX, mouseY);
        if (tip != null) {
            gg.renderTooltip(Minecraft.getInstance().font, tip, mouseX, mouseY);
        }
    }
}
