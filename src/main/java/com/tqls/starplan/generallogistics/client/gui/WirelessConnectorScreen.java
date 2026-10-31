package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;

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
public class WirelessConnectorScreen extends FitContainerScreen<WirelessConnectorMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 84;
    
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
        
        // Initialize channel input（P-8 顺手低危项：硬编码英文字面量 → 翻译键，键已存在）
        this.channelInput = new EditBox(this.font, this.leftPos + 8, this.topPos + 34, 172, 16,
                Component.translatable("gui.general_logistics.channel_current"));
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
        // 9 参 blit 显式纹理尺寸（256×360）：7 参版本硬编码 256×256 基准，
        // v=360/256>1 超界 + REPEAT 回卷导致下半区重复显示上半区（t1 核实定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        // A8 观感修正（用户截图反馈）：补当前频道信息——画在 accent 淡染横带（y34..45）上，
        // 输入框内容即编辑值；空输入关窗 = 断开（P-8 服务端语义）。
        gg.drawString(this.font,
                Component.translatable("gui.general_logistics.channel_subtitle",
                        this.channelInput.getValue().isEmpty()
                                ? Component.translatable("gui.general_logistics.channel_none").getString()
                                : this.channelInput.getValue()),
                24, 22, 0xE8E8E8, false);
        // 无玩家背包槽（本 GUI 仅频道配置），故不画 playerInventoryTitle。
    }

    @Override
    public void onClose() {
        // 问题8（P-8/RC-11）+ 用户实测修正：关窗回传频道——必须先读输入框当前值回写菜单
        // （此前发的是 menu.getChannel()＝打开时旧值，用户输入的新频道名从未生效
        // ＝"无线连接器无法连接频道"的直接根因），再在 super.onClose() 之前发送
        // （vanilla 先发 ServerboundContainerClosePacket，removed() 阶段服务端
        // GUI 归属校验拒收；同 PipeScreen.onClose 先例）。空串 = 断开（服务端语义）。
        String edited = this.channelInput != null ? this.channelInput.getValue() : menu.getChannel();
        menu.setChannel(edited == null ? "" : edited.trim());
        com.tqls.starplan.generallogistics.network.SyncConnectorChannelPacket packet =
                new com.tqls.starplan.generallogistics.network.SyncConnectorChannelPacket(
                        menu.getPos(), menu.getChannel());
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(packet);
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 回传只走 onClose()（用户主动关窗）；removed() 阶段 containerMenu 已重置，
        // 服务端归属校验会拒收（P-8 时序硬约束）。
    }
}
