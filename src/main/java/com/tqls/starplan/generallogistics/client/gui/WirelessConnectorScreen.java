package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public class WirelessConnectorScreen extends AbstractContainerScreen<WirelessConnectorMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("general_logistics", "textures/gui/wireless.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 360;
    
    private EditBox channelInput;
    private String currentChannel;
    private List<String> channels;

    public WirelessConnectorScreen(WirelessConnectorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.currentChannel = menu.getChannel();
        this.channels = menu.getChannels();
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
        
        // Initialize channel input
        this.channelInput = new EditBox(this.font, this.leftPos + 8, this.topPos + 56, 172, 16, Component.literal("channel"));
        this.channelInput.setMaxLength(64);
        this.channelInput.setValue(this.currentChannel);
        this.addRenderableWidget(this.channelInput);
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
