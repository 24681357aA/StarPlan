package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.UniversalPipeMenu;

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
public class UniversalPipeScreen extends FitContainerScreen<UniversalPipeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/universal_pipe.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 262;
    
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** P-10：tag 输入框 + 编辑态（三页共用一个 EditBox，切页存旧载新后清空输入）。 */
    private net.minecraft.client.gui.components.EditBox tagInput;
    private Button listBtn, tagBtn, blacklistBtn, ignoreNbtBtn, ignoreDurabilityBtn, rrBtn, nearestBtn, farthestBtn;
    private int editingIndex = -1;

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
                .bounds(this.leftPos + 8, this.topPos + 74, 40, 12).build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.type.fluid"),
                b -> switchTab(UniversalPipeMenu.TYPE_FLUID))
                .bounds(this.leftPos + 50, this.topPos + 74, 40, 12).build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.type.gas"),
                b -> switchTab(UniversalPipeMenu.TYPE_GAS))
                .bounds(this.leftPos + 92, this.topPos + 74, 40, 12).build());

        // P-10：tag 编辑基建（输入框 @(47,210) + 列表 y232 起；与 PipeScreen 同款交互）。
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos, () -> this.filterMode == 1, 130);
        this.addRenderableWidget(this.tagInput);

        // 过滤模式：列表 / 标签
        this.listBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.filter_mode.list"),
                b -> { this.filterMode = 0; this.menu.setFilterMode(0); syncPipeMode(); })
                .bounds(this.leftPos + 8, this.topPos + 88, 60, 12).build());
        this.tagBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.filter_mode.tag"),
                b -> { this.filterMode = 1; this.menu.setFilterMode(1); syncPipeMode(); })
                .bounds(this.leftPos + 72, this.topPos + 88, 60, 12).build());
        // 匹配开关：黑/白名单 + 忽略 NBT + 忽略耐久
        this.blacklistBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.blacklist"),
                b -> { this.blacklist = !this.blacklist; this.menu.setBlacklist(this.blacklist); refreshPipeButtons(); })
                .bounds(this.leftPos + 8, this.topPos + 102, 52, 12).build());
        this.ignoreNbtBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.ignore_nbt"),
                b -> { this.ignoreNbt = !this.ignoreNbt; this.menu.setIgnoreNbt(this.ignoreNbt); refreshPipeButtons(); })
                .bounds(this.leftPos + 60, this.topPos + 102, 52, 12).build());
        this.ignoreDurabilityBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.ignore_durability"),
                b -> { this.ignoreDurability = !this.ignoreDurability; this.menu.setIgnoreDurability(this.ignoreDurability); refreshPipeButtons(); })
                .bounds(this.leftPos + 112, this.topPos + 102, 52, 12).build());
        // 传输模式：均分 / 最近优先 / 最远优先
        this.rrBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.round_robin"),
                b -> { this.transferMode = 0; this.menu.setTransferMode(0); refreshPipeButtons(); })
                .bounds(this.leftPos + 8, this.topPos + 116, 52, 12).build());
        this.nearestBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.nearest"),
                b -> { this.transferMode = 1; this.menu.setTransferMode(1); refreshPipeButtons(); })
                .bounds(this.leftPos + 60, this.topPos + 116, 52, 12).build());
        this.farthestBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.farthest"),
                b -> { this.transferMode = 2; this.menu.setTransferMode(2); refreshPipeButtons(); })
                .bounds(this.leftPos + 112, this.topPos + 116, 52, 12).build());
        refreshPipeButtons();
    }

    private void syncPipeMode() {
        GLTagEditor.syncVisible(this.tagInput, this.filterMode == 1);
        if (this.filterMode != 1) {
            this.tagInput.setValue("");
            this.editingIndex = -1;
        }
        refreshPipeButtons();
    }

    private void refreshPipeButtons() {
        if (this.listBtn != null) this.listBtn.setMessage(Component.literal(this.filterMode == 0 ? "▶ " : "").append(Component.translatable("gui.general_logistics.filter_mode.list")));
        if (this.tagBtn != null) this.tagBtn.setMessage(Component.literal(this.filterMode == 1 ? "▶ " : "").append(Component.translatable("gui.general_logistics.filter_mode.tag")));
        if (this.blacklistBtn != null) this.blacklistBtn.setMessage(Component.translatable(this.blacklist ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"));
        if (this.ignoreNbtBtn != null) this.ignoreNbtBtn.setMessage(Component.translatable(this.ignoreNbt ? "gui.general_logistics.ignore_nbt" : "gui.general_logistics.enable_nbt"));
        if (this.ignoreDurabilityBtn != null) this.ignoreDurabilityBtn.setMessage(Component.translatable(this.ignoreDurability ? "gui.general_logistics.ignore_durability" : "gui.general_logistics.enable_durability"));
        if (this.rrBtn != null) this.rrBtn.setMessage(Component.literal(this.transferMode == 0 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.round_robin")));
        if (this.nearestBtn != null) this.nearestBtn.setMessage(Component.literal(this.transferMode == 1 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.nearest")));
        if (this.farthestBtn != null) this.farthestBtn.setMessage(Component.literal(this.transferMode == 2 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.farthest")));
    }

    private void switchTab(int newType) {
        this.menu.setType(newType);
        this.type = newType;
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
        // P-10 防残留：切页后菜单 tag 现值已载新页，输入框与编辑态必须清空，
        // 防上一页的编辑内容误提交到新页（方案 P-10 风险项）。
        if (this.tagInput != null) {
            GLTagEditor.syncVisible(this.tagInput, this.filterMode == 1);
            this.tagInput.setValue("");
        }
        this.editingIndex = -1;
        refreshPipeButtons();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交——editingIndex≥0 走 editTag，否则 addTag（当前页 menu）。
        if (this.filterMode == 1 && GLTagEditor.submitOnEnter(this.tagInput, keyCode)) {
            String value = this.tagInput.getValue();
            boolean ok = this.editingIndex >= 0 ? this.menu.editTag(this.editingIndex, value)
                    : this.menu.addTag(value);
            if (ok) {
                this.tagInput.setValue("");
                this.editingIndex = -1;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境录入通道）。
        if (this.filterMode == 0 && GLTagEditor.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), 16)) {
            return true;
        }
        // P-10：tag 列表点击（左键编辑 / 右键删除），先于 super 吞事件。
        if (this.filterMode == 1) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 130);
            if (hit >= 0) {
                if (button == 0) {
                    this.editingIndex = hit;
                    this.tagInput.setValue(this.menu.getTags().get(hit));
                    this.tagInput.setFocused(true);
                } else if (button == 1) {
                    this.menu.removeTag(hit);
                    if (this.editingIndex == hit) {
                        this.editingIndex = -1;
                        this.tagInput.setValue("");
                    }
                }
                return true;
            }
        }
        return false;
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
        
        // 槽内物品由 AbstractContainerScreen.render 统一渲染，此处勿重复 renderSlot（否则"两份"+错位）。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, 173, 0xE8E8E8);
        // P-10：当前页 tag 列表 + 悬停提示。
        if (this.filterMode == 1) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos, this.editingIndex, 130);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 130);
            if (hit >= 0) {
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        mouseX, mouseY);
            }
        }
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
