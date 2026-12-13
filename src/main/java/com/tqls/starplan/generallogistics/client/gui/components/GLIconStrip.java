package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 背包正上方横排图标条（AE2 Terminal 底部深带同款位置，设计方案 v3 §2/§4）：
 * 承载 {@link GLSettingButton} 列表，条尾可追加。
 *
 * <p>布局容器（本身不是控件）：宿主 Screen {@code addRenderableWidget(strip)} 先于
 * 各按钮注册（渲染顺序：深带先画、按钮后画覆盖），按钮 x 由 {@link #addButton}
 * 按 18×18 / 步进 20 / 垂直居中自动排位，后续新功能从条尾追加不挤主体。</p>
 *
 * <p><b>2026-11-28：默认不画深带底色</b>。贴图已由作者手绘（pipe.png 等），
 * 代码再叠一层 TOOL_BG 属于重复绘制，视觉上会把按钮背景压成一条深色带。
 * 需要深带的旧屏可显式 {@link #setBackground(boolean) true} 恢复。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLIconStrip implements Renderable {
    public static final int HEIGHT = 20;

    private final int x;
    private final int y;
    private final int width;
    private final List<GLSettingButton> buttons = new ArrayList<>();
    /** 条尾追加游标（下一枚按钮的槽位序号）。 */
    private int nextSlot;
    /** 是否绘制深带底色（2026-11-28 默认 false：贴图自带背景，代码不再叠画）。 */
    private boolean background = false;
    /**
     * 按钮垂直微调（px，正=下移）。各屏留白区高度不同，需要像素级对齐时单独调，
     * 不影响 {@link #addButton} 的水平排位逻辑。
     */
    private int buttonOffsetY = 0;

    /** @param x/y GUI 本地坐标（topPos 之后的常量，勿传绝对屏坐标）。 */
    public GLIconStrip(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    /** 显式控制是否绘制深带底色（默认 false；仅未换新贴图的旧屏需要 true）。 */
    public void setBackground(boolean draw) {
        this.background = draw;
    }

    /** 按钮垂直微调（px，正=下移，负=上移）。须在 {@link #addButton} 之前调用才生效。 */
    public void setButtonOffsetY(int offsetY) {
        this.buttonOffsetY = offsetY;
        // 已添加的按钮同步位移，支持运行期调整。
        for (GLSettingButton b : this.buttons) {
            b.setY(this.y + 1 + this.buttonOffsetY);
        }
    }

    /** 条尾追加一枚设置按钮并自动排位；返回原按钮便于链式 addRenderableWidget。 */
    public GLSettingButton addButton(GLSettingButton button) {
        button.setPosition(this.x + 2 + this.nextSlot * 20, this.y + 1 + this.buttonOffsetY);
        this.buttons.add(button);
        this.nextSlot++;
        return button;
    }

    public List<GLSettingButton> getButtons() {
        return List.copyOf(this.buttons);
    }

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (this.background) {
            gg.fill(this.x, this.y, this.x + this.width, this.y + HEIGHT,
                    0xFF000000 | GLGuiColors.TOOL_BG);
        }
    }
}
