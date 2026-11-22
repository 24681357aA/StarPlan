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
    public static final int TAB_SIZE = 18;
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
        if (mouseY < this.y || mouseY >= this.y + TAB_SIZE) {
            return -1;
        }
        for (int i = 0; i < this.tabs.size(); i++) {
            int tx = this.x + i * STEP;
            if (mouseX >= tx && mouseX < tx + TAB_SIZE) {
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
                    && mouseX < tx + TAB_SIZE && mouseY < this.y + TAB_SIZE;
            // 深色方块；选中提亮 + accent 描边（参考图实证的选中态）。
            int bg = selected
                    ? GLGuiColors.mix(GLGuiColors.BUTTON_BG, GLGuiColors.HIGHLIGHT, 0.22F)
                    : GLGuiColors.BUTTON_BG;
            gg.fill(tx, this.y, tx + TAB_SIZE, this.y + TAB_SIZE, 0xFF000000 | bg);
            if (selected) {
                gg.renderOutline(tx, this.y, TAB_SIZE, TAB_SIZE, 0xFF000000 | this.accent);
            } else if (hovered) {
                gg.renderOutline(tx, this.y, TAB_SIZE, TAB_SIZE, 0xFF000000 | GLGuiColors.HIGHLIGHT);
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            // 9 参显式纹理尺寸（icons.png，GLSettingButton.TEX_W/H 同源）；每格 16×16。
            gg.blit(GLSettingButton.ICONS, tx + 1, this.y + 1,
                    tab.spriteIndex() * GLSettingButton.ICON_SIZE, 0,
                    GLSettingButton.ICON_SIZE, GLSettingButton.ICON_SIZE,
                    GLSettingButton.TEX_W, GLSettingButton.TEX_H);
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
