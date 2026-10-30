package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncRouterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 无线频道配置 GUI（阶段 3 偏差 3 收尾，本任务补充项 1）。
 *
 * <p>回写链与 PipeScreen/UniversalPipeScreen 同款：{@link #onClose()} 在
 * {@code super.onClose()}（内部先发 ServerboundContainerClosePacket）<b>之前</b>
 * 把整包配置发回服务端——{@code SyncRouterPacket.handle} 的 GUI 归属校验要求
 * {@code player.containerMenu} 仍是本菜单，TCP 顺序保证本包先于关闭包被处理；
 * {@code removed()} 不回传（旁路关闭场景归属校验会拒收，见 t3/1.7d 的时机纠偏）。</p>
 *
 * <p>服务端消费：{@code SyncRouterPacket.handle}（五道守卫同款）→
 * {@code WirelessManagerTileEntity.applyChannelConfig(channel, cfg)}（本批补接的
 * 无线分支，与 Router 分支并列、互不穿透）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class WirelessChannelScreen extends AbstractContainerScreen<WirelessChannelMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless_channel.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 360;

    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;

    public WirelessChannelScreen(WirelessChannelMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        // 读菜单现值（菜单构造已从服务端 payload 初始化，不再硬编码）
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

        // 模式按钮（列表/标签过滤切换，写回菜单；关 GUI 随 buildConfig 整包回传）
        Button modeBtn = Button.builder(modeLabel(), b -> {
            this.filterMode = (this.filterMode == 0) ? 1 : 0;
            this.menu.setFilterMode(this.filterMode);
            b.setMessage(modeLabel());
        }).bounds(this.leftPos + 47, this.topPos + 98, 60, 12).build();
        this.addRenderableWidget(modeBtn);

        // 黑白名单按钮
        Button sideBtn = Button.builder(sideLabel(), b -> {
            this.blacklist = !this.blacklist;
            this.menu.setBlacklist(this.blacklist);
            b.setMessage(sideLabel());
        }).bounds(this.leftPos + 111, this.topPos + 98, 60, 12).build();
        this.addRenderableWidget(sideBtn);
    }

    private Component modeLabel() {
        return Component.translatable(this.filterMode == 0
                ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag");
    }

    private Component sideLabel() {
        return Component.translatable(this.blacklist
                ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist");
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
        // 频道副标题（服务端 payload 的 Channel 已进菜单）
        gg.drawString(this.font,
                Component.translatable("gui.general_logistics.channel_subtitle", this.menu.getChannel()),
                8, 18, 0xE8E8E8, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, this.imageHeight - 96 + 2, 0xE8E8E8);
    }

    @Override
    public void onClose() {
        // 阶段 3 偏差 3 收尾：关 GUI 时把整包配置发回服务端（SyncRouterPacket → applyChannelConfig）。
        // 必须在 super.onClose() 之前发送（GUI 归属校验时序，同 PipeScreen/UniversalPipeScreen）。
        PacketDistributor.sendToServer(new SyncRouterPacket(menu.getManagerPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 旁路关闭（死亡/服务端强关）不在此回传，配置保存走 onClose()（同 1.7d 时机语义）。
    }
}
