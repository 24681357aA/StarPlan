package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 背包正上方横排图标条（AE2 Terminal 底部深带同款位置，设计方案 v3 §2/§4）：
 * #9A9FB4 深带横排（高 20），承载 {@link GLSettingButton} 列表，条尾可追加。
 *
 * <p>布局容器（本身不是控件）：宿主 Screen {@code addRenderableWidget(strip)} 先于
 * 各按钮注册（渲染顺序：深带先画、按钮后画覆盖），按钮 x 由 {@link #addButton}
 * 按 18×18 / 步进 20 / 垂直居中自动排位，后续新功能从条尾追加不挤主体。</p>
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

    /** @param x/y GUI 本地坐标（topPos 之后的常量，勿传绝对屏坐标）。 */
    public GLIconStrip(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    /** 条尾追加一枚设置按钮并自动排位；返回原按钮便于链式 addRenderableWidget。 */
    public GLSettingButton addButton(GLSettingButton button) {
        button.setPosition(this.x + 2 + this.nextSlot * 20, this.y + 1);
        this.buttons.add(button);
        this.nextSlot++;
        return button;
    }

    public List<GLSettingButton> getButtons() {
        return List.copyOf(this.buttons);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        gg.fill(this.x, this.y, this.x + this.width, this.y + HEIGHT,
                0xFF000000 | GLGuiColors.TOOL_BG);
    }
}
