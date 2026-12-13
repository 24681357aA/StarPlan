package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 顶部 tab 条（设计方案 v3 §4）：浅灰 tab + 选中项 accent 下划线。
 *
 * <p>一期 PipeScreen 不用（单介质无页切换），组件库随一期交付，供二期
 * UniversalPipeScreen（物品/流体/气体）与 RouterScreen（整体/物品/流体/气体）复用。
 * 点击处理由宿主 Screen 通过 {@link #tabAt(double, double)} 命中测试后调
 * {@link #setSelected(String)}。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLTabBar implements Renderable {
    public static final int HEIGHT = 14;

    /** 单个 tab：稳定 id + 显示标签。 */
    public record Tab(String id, Component label) {
    }

    private final int x;
    private final int y;
    private final int width;
    private final List<Tab> tabs;
    private final int accent;
    private String selectedId;

    public GLTabBar(int x, int y, int width, List<Tab> tabs, String selectedId, int accent) {
        this.x = x;
        this.y = y;
        this.width = width;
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

    /** GUI 坐标命中测试：返回 tab 下标，未命中返回 -1（宿主接点击用）。 */
    public int tabAt(double guiX, double guiY) {
        if (guiY < this.y || guiY >= this.y + HEIGHT) {
            return -1;
        }
        int tabW = this.width / this.tabs.size();
        int idx = (int) ((guiX - this.x) / tabW);
        return (idx >= 0 && idx < this.tabs.size() && guiX >= this.x) ? idx : -1;
    }

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int tabW = this.width / this.tabs.size();
        for (int i = 0; i < this.tabs.size(); i++) {
            Tab tab = this.tabs.get(i);
            int tx = this.x + i * tabW;
            boolean selected = tab.id().equals(this.selectedId);
            // 浅灰 tab 块；选中项提亮为高光。
            gg.fill(tx, this.y, tx + tabW - 1, this.y + HEIGHT,
                    0xFF000000 | (selected ? GLGuiColors.HIGHLIGHT : GLGuiColors.CONTENT));
            // 选中项 accent 下划线（饱和色在浅灰底上对比良好）。
            if (selected) {
                gg.fill(tx, this.y + HEIGHT - 2, tx + tabW - 1, this.y + HEIGHT,
                        0xFF000000 | this.accent);
            }
            int textW = font.width(tab.label());
            int color = selected ? GLGuiColors.TEXT_MAIN : GLGuiColors.TEXT_SECONDARY;
            gg.drawString(font, tab.label(), tx + (tabW - textW) / 2, this.y + 3,
                    0xFF000000 | color, false);
        }
    }
}
