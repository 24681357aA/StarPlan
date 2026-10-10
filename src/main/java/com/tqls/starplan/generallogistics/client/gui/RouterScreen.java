package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class RouterScreen extends AbstractContainerScreen<RouterMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("general_logistics", "textures/gui/router.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 360;
    
    private int direction;
    private int type;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;

    public RouterScreen(RouterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.direction = menu.getDirection();
        this.type = menu.getFilterType();
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
        this.transferMode = menu.getInputTransferMode();
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight);
        
        for (var slot : this.menu.slots) {
            this.renderSlot(gg, slot);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0x404040, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, this.imageHeight - 96 + 2, 0x404040);
    }

    @Override
    public void removed() {
        super.removed();
        // Send config update to server
    }
}
