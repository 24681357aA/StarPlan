package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线连接器 GUI（搜索 + 创建 + 真分页版）。
 *
 * <p>布局（176×210）：标题 y6 → 当前频道副标题 y20 → 频道列表 5 行（y34..89，居中，
 * 点击即连接并即时同步）→ 搜索/输入框 y92（宽 118，实时过滤列表）+「创建频道」按钮
 * （同排右侧，点击即连接输入框中的新频道名）→ ◄ 翻页 ►（最底部，左右分布）→ 物品栏。
 *
 * <p>语义：切换频道只发生在「点击列表项 / 点创建按钮」（立即发 SyncConnectorChannelPacket，
 * 服务端立即登记 + te.syncData + 广播，Jade/连线当场刷新）；关窗不再改频道（输入框纯搜索用）。
 * 列表数据 = menu.channels + 本次会话内新连接的频道（实时更新，无需重开 GUI）。
 */
@OnlyIn(Dist.CLIENT)
public class WirelessConnectorScreen extends FitContainerScreen<WirelessConnectorMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 231;
    private static final int PAGE_SIZE = 5;

    private EditBox searchBox;
    private String connectedChannel;
    private List<String> allChannels;
    private List<String> filtered = new ArrayList<>();
    private int pageIndex = 0;
    private net.minecraft.client.gui.components.Button pagePrev, pageNext, createBtn;

    public WirelessConnectorScreen(WirelessConnectorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.connectedChannel = menu.getChannel();
        this.allChannels = new ArrayList<>(menu.getChannels());
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // 搜索/输入框（实时过滤列表）+「创建频道」按钮同排
        this.searchBox = new EditBox(this.font, this.leftPos + 8, this.topPos + 88, 118, 16,
                Component.translatable("gui.general_logistics.channel_search"));
        this.searchBox.setMaxLength(64);
        this.searchBox.setResponder(this::refilter);
        this.addRenderableWidget(this.searchBox);
        this.createBtn = this.addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatable("gui.general_logistics.channel_create"),
                b -> connectTo(this.searchBox.getValue()))
                .bounds(this.leftPos + 130, this.topPos + 88, 38, 16).build());

        // 翻页按钮：最底部一排，左右分布
        this.pagePrev = this.addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.literal("<"), b -> pageIndex = Math.max(0, pageIndex - 1))
                .bounds(this.leftPos + 20, this.topPos + 109, 20, 14).build());
        this.pageNext = this.addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.literal(">"), b -> pageIndex = Math.min(maxPageIndex(), pageIndex + 1))
                .bounds(this.leftPos + 136, this.topPos + 109, 20, 14).build());

        refilter(this.searchBox.getValue());
    }

    /** 搜索框实时过滤（输入即更新列表）。 */
    private void refilter(String text) {
        String q = text == null ? "" : text.trim().toLowerCase();
        filtered.clear();
        for (String ch : allChannels) {
            if (q.isEmpty() || ch.toLowerCase().contains(q)) {
                filtered.add(ch);
            }
        }
        // 新连接的频道若不在列表里（刚创建），补进去保证实时可见
        if (!connectedChannel.isEmpty() && !filtered.contains(connectedChannel)
                && (q.isEmpty() || connectedChannel.toLowerCase().contains(q))) {
            filtered.add(0, connectedChannel);
        }
        pageIndex = Math.min(pageIndex, maxPageIndex());
        // 单页时按钮仍显示（点了没效果），页码照常显示 1/1
    }

    private int maxPageIndex() {
        return Math.max(0, (filtered.size() - 1) / PAGE_SIZE);
    }

    /** 连接频道：立即生效（发服务端包 + 本地状态刷新 + 列表实时更新）。 */
    private void connectTo(String channel) {
        String ch = channel == null ? "" : channel.trim();
        if (ch.isEmpty()) {
            return;
        }
        this.connectedChannel = ch;
        menu.setChannel(ch);
        PacketDistributor.sendToServer(
                new com.tqls.starplan.generallogistics.network.SyncConnectorChannelPacket(menu.getPos(), ch));
        if (!allChannels.contains(ch)) {
            allChannels.add(ch);
        }
        refilter(this.searchBox.getValue());
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 9 参 blit 显式纹理尺寸；高>256 基准必须显式（回卷坑）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        // 当前连接的频道（点列表/创建后即时刷新）；未连接时值部分红色警示
        String label = Component.translatable("gui.general_logistics.channel_subtitle", "").getString();
        boolean none = this.connectedChannel.isEmpty();
        String value = none
                ? Component.translatable("gui.general_logistics.channel_none").getString()
                : this.connectedChannel;
        gg.drawString(this.font, label, 24, 18, 0xE8E8E8, false);
        gg.drawString(this.font, value, 24 + this.font.width(label), 18, none ? 0xFF5555 : 0xE8E8E8, false);
        // 频道列表：每页 5 行，居中显示；▶ = 当前连接
        int from = pageIndex * PAGE_SIZE;
        int to = Math.min(filtered.size(), from + PAGE_SIZE);
        for (int i = from; i < to; i++) {
            String ch = filtered.get(i);
            boolean cur = ch.equals(this.connectedChannel);
            String line = (cur ? "▶ " : "") + ch;
            int x = (this.imageWidth - this.font.width(line)) / 2;
            gg.drawString(this.font, line, x, 33 + (i - from) * 11, cur ? 0xE8E8E8 : 0xA0A0A0, false);
        }
        if (filtered.isEmpty()) {
            // 搜索无结果：居中显示大红「无」+ 下一行小字「可创建频道」
            var pose = gg.pose();
            pose.pushPose();
            pose.translate(this.imageWidth / 2.0F, 36, 0);
            pose.scale(1.5F, 1.5F, 1.0F);
            String empty = Component.translatable("gui.general_logistics.none").getString();
            gg.drawString(this.font, empty, -this.font.width(empty) / 2, 0, 0xFF5555, false);
            pose.popPose();
            String hint = Component.translatable("gui.general_logistics.channel_can_create").getString();
            int hx = (this.imageWidth - this.font.width(hint)) / 2;
            gg.drawString(this.font, hint, hx, 58, 0xA0A0A0, false);
        }
        // 页码：两个翻页按钮之间，居中（单页显示 1/1）
        int pages = maxPageIndex() + 1;
        String page = (pageIndex + 1) + "/" + pages;
        int px = (this.imageWidth - this.font.width(page)) / 2;
        gg.drawString(this.font, page, px, 112, 0xA0A0A0, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, 129, 0xE8E8E8);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;
            if (relX >= 8 && relX <= 168 && relY >= 33 && relY < 88) {
                int row = (relY - 33) / 11;
                int idx = pageIndex * PAGE_SIZE + row;
                if (idx >= 0 && idx < filtered.size()) {
                    connectTo(filtered.get(idx));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && maxPageIndex() > 0) {
            pageIndex = Math.max(0, Math.min(maxPageIndex(), pageIndex + (scrollY > 0 ? -1 : 1)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        // 语义（用户确认）：切换频道只发生在「点击列表项 / 创建按钮」（connectTo 已即时发包）。
        // 关窗不再把搜索框内容当频道回传——搜索框纯过滤用，避免误连。
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
    }
}
