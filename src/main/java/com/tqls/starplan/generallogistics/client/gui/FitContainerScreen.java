package com.tqls.starplan.generallogistics.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public abstract class FitContainerScreen extends AbstractContainerScreen<AbstractContainerMenu> {
    protected final long openStart = System.currentTimeMillis();
    protected float fitScale = 1.0F;
    protected float fitCx;
    protected float fitCy;

    protected FitContainerScreen(AbstractContainerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        recomputeFit();
    }

    protected final void recomputeFit() {
        this.fitScale = Math.min(1.0F, Math.min((float) this.width / (float) this.imageWidth, (float) this.height / (float) this.imageHeight));
        this.fitCx = (float) this.width / 2.0F;
        this.fitCy = (float) this.height / 2.0F;
    }

    public double toGuiX(double x) {
        return (double) this.fitCx + (x - (double) this.fitCx) / (double) this.fitScale;
    }

    public double toGuiY(double y) {
        return (double) this.fitCy + (y - (double) this.fitCy) / (double) this.fitScale;
    }

    public int toScreenX(int x) {
        return Math.round(this.fitCx + ((float) x - this.fitCx) * this.fitScale);
    }

    public int toScreenY(int y) {
        return Math.round(this.fitCy + ((float) y - this.fitCy) * this.fitScale);
    }

    protected final void pushFit(GuiGraphics gg) {
        if (this.fitScale < 1.0F) {
            gg.pose().pushPose();
            gg.pose().translate(this.fitCx, this.fitCy, 0.0F);
            gg.pose().scale(this.fitScale, this.fitScale, 1.0F);
            gg.pose().translate(-this.fitCx, -this.fitCy, 0.0F);
        }
    }

    protected final void popFit(GuiGraphics gg) {
        if (this.fitScale < 1.0F) {
            gg.pose().popPose();
        }
    }
}
