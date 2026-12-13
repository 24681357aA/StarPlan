package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.generallogistics.client.gui.components.GLFlatButton;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLScrollbar;
import com.tqls.starplan.generallogistics.client.gui.components.GLSettingButton;
import com.tqls.starplan.generallogistics.client.gui.components.GLStatusLine;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线连接器 GUI（三期 AE2 风格重设计，设计方案 v3 §5.4，176×231 浅灰紫，accent 珊瑚红）：
 * <ul>
 *   <li>顶部 {@link GLStatusLine} 状态行：当前频道（未连接 = 红字警示，保留旧语义）；</li>
 *   <li>频道列表 = 行条目（CONTENT 底 + 细描边 + 左端 accent 竖条 + 频道名 + 右端
 *       当前连接徽章），**滚动浏览替代翻页**——原翻页（PAGE_SIZE/pageIndex/◄►按钮）
 *       实测为客户端本地分页（数据来自 menu.getChannels() 一次性 payload，无服务端
 *       分页包），故改为滚轮 + 滚动条，数据层不变；</li>
 *   <li>搜索框（GLSearchBox 样式：浅底深字）+ 右端 "+" 图标按钮（创建频道，点击即
 *       连接输入框内容，语义同旧「创建」按钮）；</li>
 *   <li>底部 vanilla 宽按钮「断开连接」：发送空频道名——服务端
 *       {@code SyncConnectorChannelPacket} 已定义空串 = 断开（te.setChannel("") +
 *       storage.remove），此前 GUI 未暴露该语义；</li>
 *   <li>连接语义不变：切换频道只发生在「点击列表项 / 点创建按钮」（即点即发
 *       {@code SyncConnectorChannelPacket}，服务端登记 + syncData + 全服广播），
 *       关窗不回传（搜索框纯过滤用）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class WirelessConnectorScreen extends FitContainerScreen<WirelessConnectorMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 231;
    /** 布局常量（与 wireless.png 三处同步）。 */
    private static final int LIST_Y = 35;
    private static final int LIST_H = 56;
    private static final int LIST_W = 150;
    private static final int ROW_H = 14;
    private static final int VISIBLE_ROWS = LIST_H / ROW_H;
    private static final int SEARCH_Y = 95;
    private static final int INVENTORY_LABEL_Y = 131;
    /** 浅底深字（0xE8E8E8 全废弃）。 */
    private static final int TEXT_MAIN = GLGuiColors.TEXT_MAIN;
    private static final int TEXT_SECONDARY = GLGuiColors.TEXT_SECONDARY;
    /** 无线连接器 accent（珊瑚红，与 wireless.png 标题竖条同色）。 */
    private static final int ACCENT = GLGuiColors.ACCENT_CORAL;

    private EditBox searchBox;
    private GLStatusLine statusLine;
    /** "+" 创建频道图标按钮（深色方块 + icons.png 加号 sprite 19）。 */
    private CreateButton createBtn;
    private GLFlatButton disconnectBtn;
    private String connectedChannel;
    private List<String> allChannels;
    private List<String> filtered = new ArrayList<>();
    /** 滚动浏览：由 GLScrollbar 组件持有状态（2026-11-28 方案 B 统一，替换手写 scrollOffset）。 */
    private GLScrollbar scrollbar;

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

        this.statusLine = new GLStatusLine(this.leftPos + 7, this.topPos + 17, 162);

        // 列表滚动条（方案 B）：贴列表右缘外侧，与列表同高；轨道由 PNG 背景烘焙。
        this.scrollbar = new GLScrollbar(this.leftPos + 160, this.topPos + LIST_Y, LIST_H);

        // 搜索框（GLSearchBox 样式：PNG 已画浅底框，EditBox 去边框 + 深字，实时过滤列表）。
        this.searchBox = new EditBox(this.font, this.leftPos + 10, this.topPos + SEARCH_Y + 2, 114, 12,
                Component.translatable("gui.general_logistics.channel_search"));
        this.searchBox.setMaxLength(64);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(TEXT_MAIN);
        this.searchBox.setTextColorUneditable(TEXT_MAIN);
        this.searchBox.setResponder(t -> refilter());
        this.addRenderableWidget(this.searchBox);

        this.createBtn = this.addRenderableWidget(new CreateButton(this.leftPos + 130, this.topPos + SEARCH_Y,
                Component.translatable("gui.general_logistics.channel_create"),
                b -> connectTo(this.searchBox.getValue())));

        // 底部宽按钮行：断开连接（空频道名 = 服务端断开语义）。
        // 2026-11-22：AE2 风格化——#413F54 暗底+浅字，hover 提亮+accent 描边（GLFlatButton）。
        this.disconnectBtn = this.addRenderableWidget(new GLFlatButton(
                this.leftPos + 58, this.topPos + 114, 60, 14,
                Component.translatable("gui.general_logistics.connector.disconnect"),
                ACCENT, "disconnect",
                b -> connectTo("")));

        refilter();
        refreshStatus();
    }

    /** 状态行重建：当前频道（未连接 = 红字）。 */
    private void refreshStatus() {
        boolean none = this.connectedChannel.isEmpty();
        Component value = none
                ? Component.translatable("gui.general_logistics.channel_none").withStyle(ChatFormatting.RED)
                : Component.literal(this.connectedChannel);
        this.statusLine.setText(Component.translatable("gui.general_logistics.channel_current")
                .append("：").append(value));
    }

    /** 搜索框实时过滤（输入即更新列表），滚动位置按新结果钳制。 */
    private void refilter() {
        String q = this.searchBox.getValue().trim().toLowerCase();
        List<String> next = new ArrayList<>();
        for (String ch : allChannels) {
            if (q.isEmpty() || ch.toLowerCase().contains(q)) {
                next.add(ch);
            }
        }
        // 新连接的频道若不在列表里（刚创建），补进去保证实时可见（旧语义保留）。
        if (!connectedChannel.isEmpty() && !next.contains(connectedChannel)
                && (q.isEmpty() || connectedChannel.toLowerCase().contains(q))) {
            next.addFirst(connectedChannel);
        }
        filtered = next;
        syncScrollbar();
    }

    /** 列表数据变化后同步滚动条范围（总数 - 可见行数 = 最大偏移）。 */
    private void syncScrollbar() {
        if (this.scrollbar != null) {
            this.scrollbar.setRange(0, Math.max(0, filtered.size() - VISIBLE_ROWS), VISIBLE_ROWS);
        }
    }

    private int currentScroll() {
        return this.scrollbar == null ? 0 : this.scrollbar.getCurrentScroll();
    }

    /** 连接频道：立即生效（发服务端包 + 本地状态刷新 + 列表实时更新）。空串 = 断开。 */
    private void connectTo(String channel) {
        String ch = channel == null ? "" : channel.trim();
        this.connectedChannel = ch;
        menu.setChannel(ch);
        PacketDistributor.sendToServer(
                new com.tqls.starplan.generallogistics.network.SyncConnectorChannelPacket(menu.getPos(), ch));
        if (!ch.isEmpty() && !allChannels.contains(ch)) {
            allChannels.add(ch);
        }
        refilter();
        refreshStatus();
        this.disconnectBtn.active = !ch.isEmpty();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 列表区滚轮滚动（数据层不变，仅视图状态）——统一交给 GLScrollbar 组件。
        if (scrollY != 0 && this.scrollbar != null) {
            double gy = toGuiY(mouseY);
            if (gy >= this.topPos + LIST_Y && gy < this.topPos + LIST_Y + LIST_H
                    && this.scrollbar.onMouseWheel(scrollY)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 滚动条优先（方案 B）：交给 GLScrollbar 判断是拖滑块还是翻页。
        // 组件用 GUI 绝对坐标，onGuiClick 收到的已是绝对坐标，直接用。
        if (this.scrollbar != null
                && this.scrollbar.onMouseDown(mouseX, mouseY, button)) {
            return true;
        }
        // 列表行点击连接（旧语义：即点即连）。
        if (button == 0) {
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;
            if (relX >= 7 && relX < 7 + LIST_W && relY >= LIST_Y && relY < LIST_Y + LIST_H) {
                int idx = currentScroll() + (relY - LIST_Y) / ROW_H;
                if (idx >= 0 && idx < filtered.size()) {
                    connectTo(filtered.get(idx));
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.scrollbar != null) {
            this.scrollbar.onMouseUp(button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // 拖拽滑块（方案 B）：滚动条自己判断是否处于拖拽态，未拖拽时返回 false 透传。
        // 组件用 GUI 绝对坐标，故传 toGuiY 换算后的值。
        if (this.scrollbar != null
                && this.scrollbar.onMouseDrag(toGuiY(mouseY))) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        // 滚动条长按翻页驱动（方案 B）。
        if (this.scrollbar != null) {
            this.scrollbar.tick();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 9 参 blit 显式纹理尺寸（176×231）：7 参版本硬编码 256×256 基准（t1 定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
        this.statusLine.render(gg, mouseX, mouseY, partialTick);
        // 频道列表行条目：CONTENT 底 + 细描边 + 左端 accent 竖条（右值/徽章在文字层）。
        int from = currentScroll();
        int to = Math.min(filtered.size(), from + VISIBLE_ROWS);
        for (int i = from; i < to; i++) {
            int ry = y + LIST_Y + (i - from) * ROW_H;
            boolean current = filtered.get(i).equals(this.connectedChannel);
            gg.fill(x + 7, ry, x + 7 + LIST_W, ry + ROW_H, 0xFF000000 | GLGuiColors.CONTENT);
            gg.renderOutline(x + 7, ry, LIST_W, ROW_H,
                    0xFF000000 | (current ? ACCENT : GLGuiColors.SLOT_DARK));
            gg.fill(x + 7, ry, x + 10, ry + ROW_H, 0xFF000000 | ACCENT);
            if (current) {
                // 当前连接徽章：accent 实心块（文字层补白字）。
                gg.fill(x + 128, ry + 3, x + 154, ry + ROW_H - 3, 0xFF000000 | ACCENT);
            }
        }
        // 滚动条滑块（方案 B：统一由 GLScrollbar 绘制，轨道由 PNG 背景烘焙）。
        if (this.scrollbar != null) {
            this.scrollbar.render(gg, mouseX, mouseY, partialTick);
        }
        // "+" 创建按钮 / 断开宽按钮为控件自绘；槽内物品由 AbstractContainerScreen.render 统一渲染。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // AE2 浅灰紫：浅底深字（设计方案 §6-9）。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, TEXT_MAIN, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, INVENTORY_LABEL_Y, TEXT_MAIN, false);
        int from = currentScroll();
        int to = Math.min(filtered.size(), from + VISIBLE_ROWS);
        int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
        for (int i = from; i < to; i++) {
            String ch = filtered.get(i);
            boolean current = ch.equals(this.connectedChannel);
            int ry = LIST_Y + (i - from) * ROW_H;
            // 行名超宽截断（徽章占右端 ~28px）；完整名走 hover tooltip。
            int maxName = current ? 116 : 142;
            String name = ellipsis(ch, maxName);
            gg.drawString(this.font, name, 14, ry + 3, current ? TEXT_MAIN : TEXT_SECONDARY, false);
            if (current) {
                Component badge = Component.translatable("gui.general_logistics.badge.current");
                int bw = this.font.width(badge);
                gg.drawString(this.font, badge, 128 + (26 - bw) / 2, ry + 3,
                        0xFFFFFFFF, false);
            }
            // 行 hover：完整频道名 tooltip（局部坐标规范：mouseX-leftPos / mouseY-topPos）。
            int relY = lmY;
            if (relY >= ry && relY < ry + ROW_H && lmX >= 7 && lmX < 7 + LIST_W
                    && this.font.width(ch) > maxName) {
                gg.renderTooltip(this.font, Component.literal(ch), lmX, lmY);
            }
        }
        // "+" 创建按钮 tooltip（GLSettingButton 模式：宿主 renderLabels 绘制）。
        if (this.createBtn.isHovered()) {
            gg.renderTooltip(this.font, this.createBtn.getMessage(), lmX, lmY);
        }
    }

    /** 等宽截断：超宽补「…」。 */
    private String ellipsis(String s, int maxWidth) {
        if (this.font.width(s) <= maxWidth) {
            return s;
        }
        while (!s.isEmpty() && this.font.width(s + "…") > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    @Override
    public void onClose() {
        // 语义（用户确认，保留）：切换频道只发生在「点击列表项 / 创建按钮 / 断开」，
        // 关窗不再把搜索框内容当频道回传——搜索框纯过滤用，避免误连。
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
    }

    /**
     * "+" 创建频道图标按钮（#413F54 深色方块 + icons.png 加号 sprite 19，
     * GLSettingButton.renderWidget 同款画法；tooltip 由宿主 renderLabels 绘制）。
     */
    private static final class CreateButton extends net.minecraft.client.gui.components.Button {
        private CreateButton(int x, int y, Component tooltip,
                             net.minecraft.client.gui.components.Button.OnPress onPress) {
            super(x, y, GLSettingButton.BTN_W, GLSettingButton.BTN_H, tooltip, onPress, net.minecraft.client.gui.components.Button.DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            boolean hovered = mouseX >= this.getX() && mouseY >= this.getY()
                    && mouseX < this.getX() + this.width && mouseY < this.getY() + this.height;
            // 2026-11-23：加号按钮也走独立贴图 btn/channel_create.png（2 格：常态/hover）。
            int u = (hovered ? 1 : 0) * GLSettingButton.BTN_W;
            gg.blit(GLSettingButton.buttonTextureByName("channel_create"),
                    this.getX(), this.getY(), u, 0,
                    GLSettingButton.BTN_W, GLSettingButton.BTN_H,
                    GLSettingButton.buttonTextureWidth("channel_create"), GLSettingButton.BTN_H);
        }
    }
}
