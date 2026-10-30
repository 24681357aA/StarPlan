package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncFilterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class UniversalPipeScreen extends AbstractContainerScreen<UniversalPipeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/universal_pipe.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 360;
    
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;

    public UniversalPipeScreen(UniversalPipeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.type = menu.getItemType();
        this.transferMode = menu.getTransferMode();
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
        // 步骤 1.7e：介质页切换按钮（物品/流体/化学）。切页前菜单会把当前页编辑值存回
        // config，再载入新页现值；关 GUI 时三套一起回传。
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.type.item"),
                b -> switchTab(UniversalPipeMenu.TYPE_ITEM))
                .bounds(this.leftPos + 47, this.topPos + 92, 40, 12).build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.type.fluid"),
                b -> switchTab(UniversalPipeMenu.TYPE_FLUID))
                .bounds(this.leftPos + 89, this.topPos + 92, 40, 12).build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.type.gas"),
                b -> switchTab(UniversalPipeMenu.TYPE_GAS))
                .bounds(this.leftPos + 131, this.topPos + 92, 40, 12).build());
    }

    private void switchTab(int newType) {
        this.menu.setType(newType);
        this.type = newType;
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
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
        
        for (var slot : this.menu.slots) {
            this.renderSlot(gg, slot);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, this.imageHeight - 96 + 2, 0xE8E8E8);
    }

    @Override
    public void onClose() {
        // 步骤 1.7d：关 GUI 时把三套过滤器整包发回服务端（统一 schema，服务端按 Filters.0/1/2 分发）。
        // 必须在 super.onClose()（内部先发 ServerboundContainerClosePacket）之前发送，
        // 否则服务端 1.8 的 GUI 归属校验会因 containerMenu 已重置而拒收。
        PacketDistributor.sendToServer(new SyncFilterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 旁路关闭（死亡/服务端强关）不在此回传，配置保存走 onClose()。
    }
}
