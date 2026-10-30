package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.tqls.starplan.generallogistics.network.SyncFilterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class PipeScreen extends AbstractContainerScreen<PipeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/pipe.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 360;
    
    private EditBox tagInput;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;

    public PipeScreen(PipeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
        this.transferMode = menu.getTransferMode();
    }

    @Override
    protected void init() {
        super.init();
        // 步骤 1.7e（X30）：tagInput 从未 init → 现在初始化；模式/黑白名单按钮写入菜单，
        // 关 GUI 时随 buildConfig 整包回传。
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        this.tagInput = new EditBox(this.font, this.leftPos + 47, this.topPos + 116, 118, 16, Component.empty());
        this.tagInput.setMaxLength(64);
        this.tagInput.setHint(Component.translatable("gui.general_logistics.tag_input_hint"));
        this.tagInput.setVisible(this.filterMode == 1);
        this.addRenderableWidget(this.tagInput);

        this.addRenderableWidget(Button.builder(
                Component.translatable(this.filterMode == 0 ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"),
                b -> {
                    this.filterMode = (this.filterMode == 0) ? 1 : 0;
                    this.menu.setFilterMode(this.filterMode);
                    this.tagInput.setVisible(this.filterMode == 1);
                    if (b instanceof Button btn) {
                        btn.setMessage(Component.translatable(this.filterMode == 0 ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"));
                    }
                }).bounds(this.leftPos + 47, this.topPos + 104, 60, 12).build());

        this.addRenderableWidget(Button.builder(
                Component.translatable(this.blacklist ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"),
                b -> {
                    this.blacklist = !this.blacklist;
                    this.menu.setBlacklist(this.blacklist);
                    if (b instanceof Button btn) {
                        btn.setMessage(Component.translatable(this.blacklist ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"));
                    }
                }).bounds(this.leftPos + 111, this.topPos + 104, 60, 12).build());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Enter 提交 tag 输入（对照 1.20.1 参考实现 257/335 两个回车键码）
        if (this.filterMode == 1 && this.tagInput != null && this.tagInput.isFocused()
                && (keyCode == 257 || keyCode == 335)) {
            if (this.menu.addTag(this.tagInput.getValue())) {
                this.tagInput.setValue("");
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
        
        // Render slots
        for (Slot slot : this.menu.slots) {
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
        // 步骤 1.7d：关 GUI 时把整包配置发回服务端（SyncFilterPacket → applyConfig）。
        // 必须在 super.onClose()（内部 player.closeContainer() 会先发
        // ServerboundContainerClosePacket）之前发送：服务端 handler 的 GUI 归属校验
        // （1.8）要求 containerMenu 仍是本菜单，TCP 顺序保证本包先于关闭包被处理。
        PacketDistributor.sendToServer(new SyncFilterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 死亡/服务端强关等旁路路径不在此回传：那些场景 containerMenu 已被重置，
        // 1.8 归属校验会拒收；用户主动关窗的配置保存走 onClose()。
    }
}
