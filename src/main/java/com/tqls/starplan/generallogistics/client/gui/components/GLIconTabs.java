package com.tqls.starplan.generallogistics.client.gui.components;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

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

    private final int x;
    private final int y;
    private final List<Tab> tabs;
    private final int accent;
    private String selectedId;

    /** @param x/y 绝对屏坐标（宿主传 {@code leftPos + n, topPos - 18} 之类，y 可为负）。 */
    public GLIconTabs(int x, int y, List<Tab> tabs, String selectedId, int accent) {
        this.x = x;
        this.y = y;
        this.tabs = List.copyOf(tabs);
        this.selectedId = selectedId;
        this.accent = accent;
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
        if (mouseY < this.y || mouseY >= this.y + TAB_H) {
            return -1;
        }
        for (int i = 0; i < this.tabs.size(); i++) {
            int tx = this.x + i * STEP;
            if (mouseX >= tx && mouseX < tx + TAB_W) {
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
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        for (int i = 0; i < this.tabs.size(); i++) {
            Tab tab = this.tabs.get(i);
            int tx = this.x + i * STEP;
            boolean selected = tab.id().equals(this.selectedId);
            boolean hovered = mouseX >= tx && mouseY >= this.y
                    && mouseX < tx + TAB_W && mouseY < this.y + TAB_H;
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

    /** 宿主 renderLabels 画页签 tooltip 的便捷入口（GLSettingButton 同款模式）。 */
    public void renderTooltip(GuiGraphics gg, int mouseX, int mouseY) {
        Component tip = tooltipAt(mouseX, mouseY);
        if (tip != null) {
            gg.renderTooltip(Minecraft.getInstance().font, tip, mouseX, mouseY);
        }
    }
}
