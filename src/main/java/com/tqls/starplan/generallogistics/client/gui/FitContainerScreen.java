package com.tqls.starplan.generallogistics.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

/**
 * 自适应缩放容器屏（P0 补齐参考版 FitContainerScreen）。
 *
 * <p>当 GUI（imageWidth×imageHeight，如 256×360）超出窗口时，按
 * {@code min(1, width/imageWidth, height/imageHeight)} 整体缩放并居中绘制，
 * 避免小屏 / 高 GUI Scale / 手机远程时底部玩家背包被裁、不可点。</p>
 *
 * <p>鼠标坐标经 {@link #toGuiX}/{@link #toGuiY} 反算回 GUI 坐标系，保证点击/悬停准确。
 * 子屏把自己的 {@code mouseClicked} 逻辑改写为 {@link #onGuiClick}（已收到反算后的 GUI 坐标）。</p>
 */
@OnlyIn(Dist.CLIENT)
public abstract class FitContainerScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected float fitScale = 1.0F;
    protected float fitCx;
    protected float fitCy;

    protected FitContainerScreen(M menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        this.recomputeFit();
    }

    protected final void recomputeFit() {
        // 参考 Pipez + EMI 源码后的决定：mod 内不做渲染缩放（缩放交给 MC 的「界面尺寸/GUI 缩放」，
        // 原生会连同 EMI 一起等比缩放）。本类保留坐标换算外壳（fitScale 恒 1 = 恒等变换）。
        this.fitScale = 1.0F;
        this.fitCx = (float) this.width / 2.0F;
        this.fitCy = (float) this.height / 2.0F;
    }

    public final double toGuiX(double x) {
        return (double) this.fitCx + (x - (double) this.fitCx) / (double) this.fitScale;
    }

    public final double toGuiY(double y) {
        return (double) this.fitCy + (y - (double) this.fitCy) / (double) this.fitScale;
    }

    public final int toScreenX(int x) {
        return Math.round(this.fitCx + ((float) x - this.fitCx) * this.fitScale);
    }

    public final int toScreenY(int y) {
        return Math.round(this.fitCy + ((float) y - this.fitCy) * this.fitScale);
    }

    public final int toScreenSize(int size) {
        return Math.round((float) size * this.fitScale);
    }

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        boolean scaled = this.fitScale < 1.0F;
        if (scaled) {
            gg.pose().pushPose();
            gg.pose().translate(this.fitCx, this.fitCy, 0.0F);
            gg.pose().scale(this.fitScale, this.fitScale, 1.0F);
            gg.pose().translate(-this.fitCx, -this.fitCy, 0.0F);
        }
        try {
            super.render(gg, (int) this.toGuiX(mouseX), (int) this.toGuiY(mouseY), partialTick);
        } finally {
            // 用 finally 保证 popPose：即使渲染中途异常也不泄漏缩放矩阵（否则后续 EMI 等
            // 也被同样缩放，且逐帧累积 → GUI 变形）。
            if (scaled) {
                gg.pose().popPose();
            }
        }
    }

    /** 子屏覆盖此方法处理（已反算到 GUI 坐标的）点击；返回 true 表示已消费。 */
    protected boolean onGuiClick(double guiX, double guiY, int button) {
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double gx = this.toGuiX(mouseX);
        double gy = this.toGuiY(mouseY);
        if (this.onGuiClick(gx, gy, button)) {
            // 2026-11-28 修复（滚动条拖不动）：Screen.mouseClicked 负责 setDragging(true)，
            // 而本分支提前 return 跳过了它 → dragging 恒 false → Screen.mouseDragged 的
            // `if (isDragging())` 不成立 → 子类的 mouseDragged 永远收不到事件（滑块拖不动）。
            // 这里手动置位，让消费了点击的子屏仍能收到后续 drag/release 事件。
            this.setDragging(true);
            return true;
        }
        return super.mouseClicked(gx, gy, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(this.toGuiX(mouseX), this.toGuiY(mouseY), button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(this.toGuiX(mouseX), this.toGuiY(mouseY), button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(this.toGuiX(mouseX), this.toGuiY(mouseY), scrollX, scrollY);
    }
}
